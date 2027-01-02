package com.sahab.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.view.accessibility.AccessibilityNodeInfo

/** Full success requires every requested step to move the same scroll container. */
internal object ScrollCompletionPolicy {
    fun isFullyVerified(requestedSteps: Int, completedSteps: Int, changedAny: Boolean): Boolean =
        requestedSteps > 0 && completedSteps >= requestedSteps && changedAny
}

/**
 * Executes bounded screen gestures and verifies movement before continuing.
 * Horizontal requests always use a directional gesture; Android's generic
 * scroll-forward action cannot reliably distinguish horizontal from vertical.
 */
internal class AccessibilityScrollController(
    private val service: SahabAccessibilityService,
    private val handler: Handler,
    private val isServiceActive: () -> Boolean
) {
    // Only one verified scroll may own the controller at a time. This also
    // gives service teardown a way to complete the outstanding callback.
    private var activeCancellation: (() -> Unit)? = null

    private companion object {
        const val MAX_SCROLL_ANCHORS = 24
        const val MAX_SCROLL_ANCHOR_DEPTH = 6
    }

    /**
     * Captures the on-screen position of a bounded number of visible
     * descendants. Text is deliberately excluded: movement evidence must not
     * retain screen content.
     */
    private fun captureScrollAnchors(target: AccessibilityNodeInfo): List<ScrollAnchor> {
        val anchors = ArrayList<ScrollAnchor>(MAX_SCROLL_ANCHORS)
        fun collect(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > MAX_SCROLL_ANCHOR_DEPTH || anchors.size >= MAX_SCROLL_ANCHORS) return
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (bounds.width() > 0 && bounds.height() > 0) {
                anchors.add(
                    ScrollAnchor(
                        className = node.className?.toString().orEmpty(),
                        top = bounds.top,
                        left = bounds.left
                    )
                )
            }
            for (index in 0 until node.childCount) {
                collect(node.getChild(index), depth + 1)
                if (anchors.size >= MAX_SCROLL_ANCHORS) return
            }
        }
        collect(target, 0)
        return anchors
    }

    fun cancelActiveOperation() {
        activeCancellation?.invoke()
    }

    private fun captureScrollPosition(
        root: AccessibilityNodeInfo,
        target: AccessibilityNodeInfo
    ): ScrollPositionSnapshot? {
        val packageName = root.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val className = target.className?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val bounds = Rect()
        target.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0 || target.windowId < 0) return null
        return ScrollPositionSnapshot(
            packageName = packageName,
            windowId = target.windowId,
            viewId = target.viewIdResourceName?.takeIf { it.isNotBlank() },
            className = className,
            left = bounds.left,
            top = bounds.top,
            right = bounds.right,
            bottom = bounds.bottom,
            anchors = captureScrollAnchors(target)
        )
    }

    /**
     * Legacy synchronous entry point retained for source compatibility.
     *
     * It deliberately dispatches at most one vertical scroll action: this API
     * has no completion callback and therefore cannot safely chain multiple
     * actions or claim that the requested number of steps completed. New
     * callers must use [scrollVerified] and inspect its postcondition.
     */
    @Deprecated("Use scrollVerified/scrollVerifiedResult; this API cannot verify completion.")
    fun scroll(direction: SahabCommand.Direction, @Suppress("UNUSED_PARAMETER") steps: Int): Boolean {
        if (!isServiceActive() ||
            direction == SahabCommand.Direction.LEFT ||
            direction == SahabCommand.Direction.RIGHT
        ) return false

        val action = if (direction == SahabCommand.Direction.DOWN) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        val currentRoot = service.currentApplicationRoot() ?: return false
        if (!isServiceActive()) return false
        val scrollable = AccessibilityNodeQueries.findScrollableNode(currentRoot) ?: currentRoot
        return try {
            scrollable.performAction(action)
        } catch (_: Exception) {
            false
        }
    }

    fun scrollVerified(
        direction: SahabCommand.Direction,
        steps: Int,
        fraction: Float,
        callback: (Boolean, Boolean) -> Unit
    ) = scrollVerified(direction, steps, fraction, null, null, callback)

    fun scrollVerified(
        direction: SahabCommand.Direction,
        steps: Int,
        fraction: Float,
        expectedPackage: String?,
        expectedScreenSignature: String?,
        callback: (Boolean, Boolean) -> Unit
    ) {
        if (activeCancellation != null) {
            callback(false, false)
            return
        }
        val initialRoot = service.currentApplicationRoot()
        val targetPackage = initialRoot?.packageName?.toString().orEmpty()
        val initialFingerprint = ScreenFingerprint.create(initialRoot)
        if (initialRoot == null || targetPackage.isBlank() ||
            (!expectedPackage.isNullOrBlank() && targetPackage != expectedPackage) ||
            (!expectedScreenSignature.isNullOrBlank() && initialFingerprint != expectedScreenSignature)
        ) {
            callback(false, false)
            return
        }

        val horizontal = direction == SahabCommand.Direction.LEFT ||
            direction == SahabCommand.Direction.RIGHT
        val action = if (direction == SahabCommand.Direction.DOWN) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        val total = steps.coerceIn(1, 10)
        val travelFraction = if (fraction.isFinite()) fraction.coerceIn(0.20f, 0.82f) else 0.50f
        var completed = 0
        var acceptedAny = false
        var changedAny = false
        var stepBeforePosition: ScrollPositionSnapshot? = null
        var finished = false
        var performNext: (() -> Unit)? = null

        fun finish() {
            if (finished) return
            finished = true
            activeCancellation = null
            // A partial multi-step scroll is not reported as full success.
            // acceptedAny remains available so callers can distinguish an
            // ambiguous partial movement from a rejected first dispatch.
            callback(
                acceptedAny,
                ScrollCompletionPolicy.isFullyVerified(total, completed, changedAny)
            )
        }

        fun verifyStep() {
            if (finished) return
            if (!isServiceActive()) {
                finish()
                return
            }
            val currentRoot = service.currentApplicationRoot()
            if (currentRoot?.packageName?.toString() != targetPackage) {
                finish()
                return
            }

            val afterTarget = AccessibilityNodeQueries.findScrollableNode(currentRoot) ?: currentRoot
            val afterPosition = captureScrollPosition(currentRoot, afterTarget)
            val changed = stepBeforePosition?.let { before ->
                AccessibilityScrollPostconditionPolicy.hasMoved(
                    before = before,
                    after = afterPosition,
                    horizontal = horizontal
                )
            } == true
            completed++
            changedAny = changedAny || changed

            // Never stack gestures while the page is loading or when movement
            // cannot be confirmed.
            if (!changed || completed >= total) finish()
            else performNext?.invoke()
        }

        fun dispatchSwipe(root: AccessibilityNodeInfo, target: AccessibilityNodeInfo) {
            val bounds = Rect()
            target.getBoundsInScreen(bounds)
            if (bounds.width() <= 0 || bounds.height() <= 0) {
                root.getBoundsInScreen(bounds)
            }
            if (bounds.width() <= 0 || bounds.height() <= 0) {
                finish()
                return
            }

            val width = bounds.width().toFloat()
            val height = bounds.height().toFloat()
            val axisLength = if (horizontal) width else height
            val minTravel = 72f * service.resources.displayMetrics.density
            val travel = (axisLength * travelFraction)
                .coerceAtLeast(minTravel)
                .coerceAtMost(axisLength * 0.82f)
            if (travel < minTravel || width < 2f || height < 2f) {
                finish()
                return
            }

            val centerX = bounds.exactCenterX()
            val centerY = bounds.exactCenterY()
            val startX: Float
            val endX: Float
            val startY: Float
            val endY: Float
            if (horizontal) {
                startX = if (direction == SahabCommand.Direction.LEFT) centerX + travel / 2f else centerX - travel / 2f
                endX = if (direction == SahabCommand.Direction.LEFT) centerX - travel / 2f else centerX + travel / 2f
                startY = centerY
                endY = centerY
            } else {
                startX = centerX
                endX = centerX
                startY = if (direction == SahabCommand.Direction.DOWN) centerY + travel / 2f else centerY - travel / 2f
                endY = if (direction == SahabCommand.Direction.DOWN) centerY - travel / 2f else centerY + travel / 2f
            }

            val marginX = width * 0.08f
            val marginY = height * 0.08f
            if (startX < bounds.left + marginX || startX > bounds.right - marginX ||
                endX < bounds.left + marginX || endX > bounds.right - marginX ||
                startY < bounds.top + marginY || startY > bounds.bottom - marginY ||
                endY < bounds.top + marginY || endY > bounds.bottom - marginY
            ) {
                finish()
                return
            }

            // A subtle arc avoids the rigid, abrupt feel of a perfectly straight
            // synthetic swipe while keeping the gesture inside the content area.
            val curve = if (horizontal) height * 0.018f else width * 0.018f
            val path = Path().apply {
                moveTo(startX, startY)
                if (horizontal) {
                    quadTo((startX + endX) / 2f, centerY + curve, endX, endY)
                } else {
                    quadTo(centerX + curve, (startY + endY) / 2f, endX, endY)
                }
            }
            val duration = (300L + (travel / service.resources.displayMetrics.density * 0.45f).toLong())
                .coerceIn(320L, 480L)
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, duration))
                .build()
            val gestureWatchdog = Runnable { finish() }
            val dispatched = AccessibilityGestureCoordinator.dispatch(
                service,
                gesture,
                timeoutMillis = 4_000L
            ) { completed ->
                handler.removeCallbacks(gestureWatchdog)
                if (completed) {
                    acceptedAny = true
                    if (!handler.postDelayed({ verifyStep() }, 550L)) finish()
                } else {
                    finish()
                }
            }
            if (dispatched) {
                // Queue acceptance is not success, but it is enough to classify
                // a missing completion/postcondition as accepted-but-unverified.
                acceptedAny = true
                // The shared gesture coordinator also owns a bounded watchdog;
                // this shorter scroll watchdog is an additional early cutoff.
                handler.postDelayed(gestureWatchdog, 2500L)
            } else {
                finish()
            }
        }

        performNext = {
            if (finished || !isServiceActive()) {
                finish()
            } else {
                val root = service.currentApplicationRoot()
                if (root == null || root.packageName?.toString() != targetPackage) {
                    finish()
                } else {
                    val scrollable = AccessibilityNodeQueries.findScrollableNode(root) ?: root
                    stepBeforePosition = captureScrollPosition(root, scrollable)
                    val accessibilityScrollAccepted = !horizontal && runCatching {
                        scrollable.performAction(action)
                    }.getOrDefault(false)
                    if (accessibilityScrollAccepted) {
                        acceptedAny = true
                        if (!handler.postDelayed({ verifyStep() }, 650L)) finish()
                    } else {
                        // Horizontal direction is explicit; never send it through
                        // the generic vertical scroll action.
                        dispatchSwipe(root, scrollable)
                    }
                }
            }
        }
        activeCancellation = { finish() }
        performNext?.invoke()
    }
}
