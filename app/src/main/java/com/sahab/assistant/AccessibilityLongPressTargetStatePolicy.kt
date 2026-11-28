package com.sahab.assistant

/**
 * Minimal, privacy-preserving state captured for one uniquely resolved long-press target.
 * No node text, content description, or user-entered value is retained.
 */
internal data class AccessibilityLongPressTargetState(
    val packageName: String,
    val windowId: Int,
    val viewIdResourceName: String?,
    val className: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val selected: Boolean,
    val checked: Boolean,
    val focused: Boolean,
    val accessibilityFocused: Boolean,
    val expanded: Boolean,
    val contextClickable: Boolean
)

internal object AccessibilityLongPressTargetStatePolicy {
    /**
     * Returns null when the target cannot be proven to be the same target in the
     * same app/window; false when identity matches but no tracked state changed.
     */
    fun hasChanged(
        before: AccessibilityLongPressTargetState?,
        after: AccessibilityLongPressTargetState?
    ): Boolean? {
        if (before == null || after == null) return null
        val sameIdentity =
            before.packageName.isNotBlank() &&
            before.packageName == after.packageName &&
            before.windowId == after.windowId &&
            before.viewIdResourceName == after.viewIdResourceName &&
            before.className == after.className &&
            before.left == after.left &&
            before.top == after.top &&
            before.right == after.right &&
            before.bottom == after.bottom
        if (!sameIdentity) return null
        return before.selected != after.selected ||
            before.checked != after.checked ||
            before.focused != after.focused ||
            before.accessibilityFocused != after.accessibilityFocused ||
            before.expanded != after.expanded ||
            before.contextClickable != after.contextClickable
    }
}
