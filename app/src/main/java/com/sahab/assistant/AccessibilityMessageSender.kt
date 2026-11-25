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

    fun sendCurrentMessage(
        expectedPackage: String? = null,
        expectedText: String? = null
    ): Boolean {
        // rootInActiveWindow may point to the system IME surface. Resolve the
        // foreground application window so Send is found in the app, not in
        // the keyboard or another accessibility window.
        val root = service.currentApplicationRoot() ?: return false
        val packageName = root.packageName?.toString().orEmpty()
        if (packageName.isBlank() || packageName == service.applicationContext.packageName ||
            (!expectedPackage.isNullOrBlank() && packageName != expectedPackage)
        ) return false

        val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root) ?: return false
        if (field.packageName?.toString() != packageName ||
            !field.isEnabled || !field.isVisibleToUser || field.isPassword
        ) return false
        val currentText = field.text?.toString().orEmpty()
        if (currentText.isBlank() || (expectedText != null && currentText != expectedText)) return false

        // ChatGPT exposes the send icon as a non-clickable child labelled
        // "إرسال رسالة"; its clickable parent is the actual action target.
        // normalizeLabel() removes Arabic hamza, so keep normalized labels here.
        val sendLabels = setOf(
            "ارسال", "ارسل", "ارسال الرسالة", "ارسال رسالة",
            "send", "send message", "send a message"
        )
        val candidates = linkedMapOf<String, AccessibilityNodeInfo>()

        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || candidates.size > 20 ||
                !node.isVisibleToUser || node.isPassword
            ) return

            val labels = listOf(
                node.text?.toString().orEmpty(),
                node.contentDescription?.toString().orEmpty(),
                node.viewIdResourceName.orEmpty()
            )
            val exactLabelMatch = labels.any { AccessibilityTargetResolver.normalizeLabel(it) in sendLabels }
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

                if (clickable != null && clickable.isClickable &&
                    clickable.isEnabled && clickable.isVisibleToUser &&
                    !clickable.isPassword
                ) {
                    val bounds = Rect()
                    clickable.getBoundsInScreen(bounds)
                    val key = listOf(
                        clickable.viewIdResourceName.orEmpty(),
                        clickable.className?.toString().orEmpty(),
                        bounds.left, bounds.top, bounds.right, bounds.bottom
                    ).joinToString("|")
                    candidates.putIfAbsent(key, clickable)
                }
            }

            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
            }
        }

        collect(root, 0)
        if (candidates.size != 1) return false
        return candidates.values.single().performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

}
