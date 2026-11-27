package com.sahab.assistant

/**
 * Content-free snapshot of one accessibility scroll container.
 *
 * Coordinates are retained only for the short verification transaction; no
 * visible text or user content is captured.
 */
internal data class ScrollPositionSnapshot(
    val packageName: String,
    val windowId: Int,
    val viewId: String?,
    val className: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val scrollX: Int,
    val scrollY: Int
)

internal object AccessibilityScrollPostconditionPolicy {
    fun hasMoved(
        before: ScrollPositionSnapshot,
        after: ScrollPositionSnapshot?,
        horizontal: Boolean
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

        return if (horizontal) before.scrollX != after.scrollX
        else before.scrollY != after.scrollY
    }
}
