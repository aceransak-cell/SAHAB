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
    val anchors: List<ScrollAnchor>
)

/**
 * One visible descendant of the scroll container, described only by its class
 * and screen position. Accessibility does not expose scroll offsets, so
 * movement is proven by comparing where the same kind of child actually sits
 * before and after the gesture.
 */
internal data class ScrollAnchor(
    val className: String,
    val top: Int,
    val left: Int
)

internal object AccessibilityScrollPostconditionPolicy {
    /** Sub-pixel noise must never be reported as a verified scroll. */
    private const val MIN_ANCHOR_DELTA_PX = 4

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

        val comparable = minOf(before.anchors.size, after.anchors.size)
        if (comparable == 0) return false
        var movedAnchors = 0
        for (index in 0 until comparable) {
            val previous = before.anchors[index]
            val current = after.anchors[index]
            if (previous.className != current.className) continue
            val delta = if (horizontal) current.left - previous.left
            else current.top - previous.top
            if (kotlin.math.abs(delta) >= MIN_ANCHOR_DELTA_PX) movedAnchors++
        }
        return movedAnchors > 0
    }
}
