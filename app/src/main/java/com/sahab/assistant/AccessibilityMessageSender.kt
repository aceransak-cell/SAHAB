package com.sahab.assistant

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Sends only through one explicit, uniquely resolved Send control in an external app.
 * It refuses ambiguous controls and never falls back to OCR for irreversible actions.
 */
internal class AccessibilityMessageSender(
    private val service: SahabAccessibilityService
) {

    private data class SendControlIdentity(
        val packageName: String,
        val windowId: Int,
        val viewId: String,
        val className: String,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int
    )

    private fun findUniqueSendControl(
        root: AccessibilityNodeInfo,
        expectedPackage: String
    ): AccessibilityNodeInfo? {
        val sendLabels = setOf(
            "ارسال", "ارسل", "ارسال الرسالة", "ارسال رسالة",
            "send", "send message", "send a message"
        )
        val candidates = linkedMapOf<SendControlIdentity, AccessibilityNodeInfo>()

        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || candidates.size > 20 ||
                node.packageName?.toString() != expectedPackage ||
                !node.isVisibleToUser || !node.isEnabled || node.isPassword
            ) return

            val labels = listOf(
                node.text?.toString().orEmpty(),
                node.contentDescription?.toString().orEmpty(),
                node.viewIdResourceName.orEmpty()
            )
            val exactLabelMatch = labels.any {
                AccessibilityTargetResolver.normalizeLabel(it) in sendLabels
            }
            val resourceIdTail = node.viewIdResourceName
                ?.substringAfterLast('/')?.lowercase().orEmpty()
            if (exactLabelMatch || resourceIdTail == "send") {
                var clickable: AccessibilityNodeInfo? = node
                var parentDepth = 0
                while (clickable != null && parentDepth < 8 &&
                    !(clickable.isClickable && clickable.isEnabled &&
                        clickable.isVisibleToUser)
                ) {
                    clickable = clickable.parent
                    parentDepth++
                }

                if (clickable != null && clickable.packageName?.toString() == expectedPackage &&
                    clickable.isClickable && clickable.isEnabled &&
                    clickable.isVisibleToUser && !clickable.isPassword
                ) {
                    val bounds = Rect()
                    clickable.getBoundsInScreen(bounds)
                    if (bounds.width() > 0 && bounds.height() > 0) {
                        val identity = SendControlIdentity(
                            packageName = expectedPackage,
                            windowId = clickable.windowId,
                            viewId = clickable.viewIdResourceName.orEmpty(),
                            className = clickable.className?.toString().orEmpty(),
                            left = bounds.left,
                            top = bounds.top,
                            right = bounds.right,
                            bottom = bounds.bottom
                        )
                        candidates.putIfAbsent(identity, clickable)
                    }
                }
            }

            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
            }
        }

        collect(root, 0)
        return candidates.values.singleOrNull()
    }

    private fun identityOf(node: AccessibilityNodeInfo): SendControlIdentity? {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return null
        return SendControlIdentity(
            packageName = node.packageName?.toString().orEmpty(),
            windowId = node.windowId,
            viewId = node.viewIdResourceName.orEmpty(),
            className = node.className?.toString().orEmpty(),
            left = bounds.left,
            top = bounds.top,
            right = bounds.right,
            bottom = bounds.bottom
        )
    }

    fun sendCurrentMessage(
        expectedPackage: String,
        expectedText: String
    ): Boolean {
        if (expectedPackage.isBlank() || expectedText.isBlank()) return false

        // Resolve only the external application window, never the active IME
        // or an unrelated overlay. Capture the focused editor identity first.
        val rootBefore = service.currentApplicationRoot() ?: return false
        if (rootBefore.packageName?.toString() != expectedPackage ||
            expectedPackage == service.applicationContext.packageName
        ) return false
        val fieldBefore = AccessibilityNodeQueries.findUniqueFocusedEditable(rootBefore)
            ?: return false
        if (fieldBefore.packageName?.toString() != expectedPackage ||
            !fieldBefore.isEnabled || !fieldBefore.isVisibleToUser || fieldBefore.isPassword ||
            fieldBefore.text?.toString().orEmpty() != expectedText
        ) return false
        val targetBefore = service.focusedInteractionTargetSnapshotForPackage(expectedPackage)
            ?: return false
        val sendBefore = findUniqueSendControl(rootBefore, expectedPackage) ?: return false
        val sendIdentityBefore = identityOf(sendBefore) ?: return false

        // Re-resolve the package, exact focused editor, and unique Send control
        // immediately before the irreversible click. Never reuse stale nodes.
        val rootCurrent = service.currentApplicationRoot() ?: return false
        if (rootCurrent.packageName?.toString() != expectedPackage) return false
        val fieldCurrent = AccessibilityNodeQueries.findUniqueFocusedEditable(rootCurrent)
            ?: return false
        if (fieldCurrent.packageName?.toString() != expectedPackage ||
            !fieldCurrent.isEnabled || !fieldCurrent.isVisibleToUser ||
            fieldCurrent.isPassword || fieldCurrent.text?.toString().orEmpty() != expectedText
        ) return false
        val targetCurrent = service.focusedInteractionTargetSnapshotForPackage(expectedPackage)
            ?: return false
        if (!targetBefore.identifiesSameTarget(targetCurrent) ||
            service.currentInteractionGeneration() != targetBefore.generation
        ) return false

        val sendCurrent = findUniqueSendControl(rootCurrent, expectedPackage) ?: return false
        if (identityOf(sendCurrent) != sendIdentityBefore) return false
        if (service.currentApplicationRoot()?.packageName?.toString() != expectedPackage ||
            service.currentInteractionGeneration() != targetBefore.generation
        ) return false

        return sendCurrent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }
}
