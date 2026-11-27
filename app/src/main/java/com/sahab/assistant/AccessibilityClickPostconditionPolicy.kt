package com.sahab.assistant

/**
 * Content-free semantic state of the exact accessibility target before/after
 * a click. No visible label or user text is retained.
 */
internal data class AccessibilityClickTargetSnapshot(
    val packageName: String,
    val windowId: Int,
    val viewId: String?,
    val className: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val checkable: Boolean,
    val checked: Boolean,
    val selected: Boolean,
    val focused: Boolean,
    val enabled: Boolean
)

internal object AccessibilityClickPostconditionPolicy {
    fun hasChanged(
        before: AccessibilityClickTargetSnapshot,
        after: AccessibilityClickTargetSnapshot?
    ): Boolean {
        after ?: return false
        if (before.packageName.isBlank() || before.packageName != after.packageName ||
            before.windowId < 0 || before.windowId != after.windowId ||
            before.className.isBlank() || before.className != after.className
        ) return false

        val sameIdentity = when {
            !before.viewId.isNullOrBlank() || !after.viewId.isNullOrBlank() ->
                !before.viewId.isNullOrBlank() && before.viewId == after.viewId
            else ->
                before.left == after.left && before.top == after.top &&
                    before.right == after.right && before.bottom == after.bottom
        }
        if (!sameIdentity) return false

        return (before.checkable || after.checkable) && before.checked != after.checked ||
            before.selected != after.selected ||
            before.focused != after.focused ||
            before.enabled != after.enabled
    }
}
