package com.sahab.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.view.accessibility.AccessibilityNodeInfo

/** Full success requires every requested scroll step to move the same app screen. */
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
    private val service: AccessibilityService,
    private val handler: Handler,
    private val isServiceActive: () -> Boolean
) {
    // Only one verified scroll may own the controller at a time. This also
    // gives service teardown a way to complete the outstanding callback.
    private var activeCancellation: (() -> Unit)? = null

    fun cancelActiveOperation() {
        activeCancellation?.invoke()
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
        var previousFingerprint = initialFingerprint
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

            completed++
            val afterFingerprint = ScreenFingerprint.create(currentRoot)
            val changed = previousFingerprint.isNotBlank() &&
                afterFingerprint.isNotBlank() &&
                previousFingerprint != afterFingerprint
            changedAny = changedAny || changed
            previousFingerprint = afterFingerprint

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
            val dispatched = service.dispatchGesture(
                gesture,
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        handler.removeCallbacks(gestureWatchdog)
                        acceptedAny = true
                        handler.postDelayed({ verifyStep() }, 550L)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        handler.removeCallbacks(gestureWatchdog)
                        finish()
                    }
                },
                handler
            )
            if (dispatched) {
                // Queue acceptance is not success; the callback and fingerprint
                // check must both complete before reporting verified movement.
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
                    if (!horizontal && scrollable.performAction(action)) {
                        acceptedAny = true
                        handler.postDelayed({ verifyStep() }, 650L)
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
