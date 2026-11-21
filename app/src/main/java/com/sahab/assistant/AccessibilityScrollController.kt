package com.sahab.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Executes bounded scroll actions and verifies screen movement between steps.
 */
internal class AccessibilityScrollController(
    private val service: AccessibilityService,
    private val handler: Handler,
    private val isServiceActive: () -> Boolean
) {

    fun scroll(direction: SahabCommand.Direction, steps: Int): Boolean {
        val action = if (direction == SahabCommand.Direction.DOWN) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        var started = false
        fun performNext(remaining: Int) {
            val currentRoot = service.rootInActiveWindow ?: return
            val scrollable = AccessibilityNodeQueries.findScrollableNode(currentRoot) ?: currentRoot
            if (!scrollable.performAction(action)) return
            started = true
            if (remaining > 1) {
                handler.postDelayed({ performNext(remaining - 1) }, 450L)
            }
        }
        performNext(steps.coerceIn(1, 10))
        return started
    }


    fun scrollVerified(
        direction: SahabCommand.Direction,
        steps: Int,
        fraction: Float,
        callback: (Boolean, Boolean) -> Unit
    ) {
        val initialRoot = service.rootInActiveWindow
        val targetPackage = initialRoot?.packageName?.toString().orEmpty()
        if (initialRoot == null || targetPackage.isBlank()) {
            callback(false, false)
            return
        }

        val action = if (direction == SahabCommand.Direction.DOWN) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        val total = steps.coerceIn(1, 10)
        val travelFraction = fraction.coerceIn(0.40f, 0.82f)
        var completed = 0
        var acceptedAny = false
        var changedAny = false
        var previousFingerprint = ScreenFingerprint.create(service.rootInActiveWindow)
        var finished = false
        var performNext: (() -> Unit)? = null

        fun finish() {
            if (finished) return
            finished = true
            callback(acceptedAny, changedAny)
        }

        fun verifyStep() {
            if (finished || !isServiceActive()) return
            val currentRoot = service.rootInActiveWindow
            if (currentRoot?.packageName?.toString() != targetPackage) {
                finish()
                return
            }

            completed++
            val afterFingerprint = ScreenFingerprint.create(service.rootInActiveWindow)
            val changed = previousFingerprint.isNotBlank() &&
                afterFingerprint.isNotBlank() &&
                previousFingerprint != afterFingerprint
            changedAny = changedAny || changed
            previousFingerprint = afterFingerprint

            // Stop on the first unverified movement. Never stack gestures while
            // the target app is loading or while its active window has changed.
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
            val minTravel = 120f * service.resources.displayMetrics.density
            val travel = (height * travelFraction).coerceAtLeast(minTravel)
                .coerceAtMost(height * 0.82f)
            if (travel < minTravel || width < 2f) {
                finish()
                return
            }

            val centerX = bounds.exactCenterX().coerceIn(
                bounds.left + width * 0.15f,
                bounds.right - width * 0.15f
            )
            val centerY = bounds.exactCenterY()
            val startY: Float
            val endY: Float
            if (direction == SahabCommand.Direction.DOWN) {
                startY = centerY + travel / 2f
                endY = centerY - travel / 2f
            } else {
                startY = centerY - travel / 2f
                endY = centerY + travel / 2f
            }
            if (startY < bounds.top || startY > bounds.bottom ||
                endY < bounds.top || endY > bounds.bottom
            ) {
                finish()
                return
            }

            val path = Path().apply {
                moveTo(centerX, startY)
                lineTo(centerX, endY)
            }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, 360L))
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
                // service.dispatchGesture() only confirms queueing. Mark success after
                // onCompleted, not before the system reports completion.
                handler.postDelayed(gestureWatchdog, 2500L)
            } else {
                finish()
            }
        }

        performNext = {
            if (finished || !isServiceActive()) {
                Unit
            } else {
                val root = service.rootInActiveWindow
                if (root == null || root.packageName?.toString() != targetPackage) {
                    finish()
                } else {
                    val scrollable = AccessibilityNodeQueries.findScrollableNode(root) ?: root
                    val accepted = scrollable.performAction(action)
                    if (accepted) {
                        acceptedAny = true
                        handler.postDelayed({ verifyStep() }, 650L)
                    } else {
                        // Video/feed surfaces often expose no ACTION_SCROLL support.
                        // Use one bounded gesture inside the active content region.
                        dispatchSwipe(root, scrollable)
                    }
                }
            }
        }
        performNext?.invoke()
    }

}
