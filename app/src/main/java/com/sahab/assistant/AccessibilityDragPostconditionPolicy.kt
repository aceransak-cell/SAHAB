package com.sahab.assistant

/**
 * Content-free snapshot used to verify a drag-and-drop postcondition.
 * Labels are used only for fresh resolution by the caller and are never stored here.
 */
internal data class AccessibilityDragPostconditionSnapshot(
    val packageName: String,
    val windowId: Int,
    val sourceViewId: String?,
    val sourceClassName: String,
    val sourceLeft: Int,
    val sourceTop: Int,
    val sourceRight: Int,
    val sourceBottom: Int,
    val destinationViewId: String?,
    val destinationClassName: String,
    val destinationLeft: Int,
    val destinationTop: Int,
    val destinationRight: Int,
    val destinationBottom: Int
)

internal object AccessibilityDragPostconditionPolicy {
    fun hasMovedToDestination(
        before: AccessibilityDragPostconditionSnapshot,
        after: AccessibilityDragPostconditionSnapshot?
    ): Boolean {
        after ?: return false
        if (before.packageName.isBlank() || before.packageName != after.packageName ||
            before.windowId < 0 || before.windowId != after.windowId ||
            before.sourceClassName.isBlank() || before.sourceClassName != after.sourceClassName ||
            before.destinationClassName.isBlank() ||
            before.destinationClassName != after.destinationClassName
        ) return false

        val sameSourceIdentity = if (
            !before.sourceViewId.isNullOrBlank() || !after.sourceViewId.isNullOrBlank()
        ) {
            !before.sourceViewId.isNullOrBlank() && before.sourceViewId == after.sourceViewId
        } else true
        val sameDestinationIdentity = if (
            !before.destinationViewId.isNullOrBlank() || !after.destinationViewId.isNullOrBlank()
        ) {
            !before.destinationViewId.isNullOrBlank() &&
                before.destinationViewId == after.destinationViewId
        } else {
            before.destinationLeft == after.destinationLeft &&
                before.destinationTop == after.destinationTop &&
                before.destinationRight == after.destinationRight &&
                before.destinationBottom == after.destinationBottom
        }
        if (!sameSourceIdentity || !sameDestinationIdentity) return false

        val sourceMoved = before.sourceLeft != after.sourceLeft ||
            before.sourceTop != after.sourceTop ||
            before.sourceRight != after.sourceRight ||
            before.sourceBottom != after.sourceBottom
        if (!sourceMoved || after.sourceRight <= after.sourceLeft ||
            after.sourceBottom <= after.sourceTop ||
            after.destinationRight <= after.destinationLeft ||
            after.destinationBottom <= after.destinationTop
        ) return false

        val sourceCenterX = after.sourceLeft + (after.sourceRight - after.sourceLeft) / 2
        val sourceCenterY = after.sourceTop + (after.sourceBottom - after.sourceTop) / 2
        return sourceCenterX >= after.destinationLeft &&
            sourceCenterX <= after.destinationRight &&
            sourceCenterY >= after.destinationTop &&
            sourceCenterY <= after.destinationBottom
    }
}
