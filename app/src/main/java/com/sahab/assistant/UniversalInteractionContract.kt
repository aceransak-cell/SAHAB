package com.sahab.assistant

/**
 * Action vocabulary for the universal interaction layer.
 *
 * This is an adapter-facing contract. Existing SahabCommand and SahabTaskAction
 * remain the public parsing/planning models until their callers are migrated.
 */
internal enum class UniversalInteractionAction {
    WRITE,
    SEARCH,
    REPLACE,
    APPEND,
    INSERT,
    SELECT,
    DELETE,
    FORMAT,
    COPY,
    UNDO,
    SEND,
    SUBMIT,
    STRUCTURED_INPUT,
    NAVIGATE
}

internal enum class UniversalInputRoute {
    ACCESSIBILITY,
    INPUT_METHOD,
    CLIPBOARD,
    NONE
}

internal enum class InteractionFieldSensitivity {
    NORMAL,
    PASSWORD,
    ONE_TIME_CODE,
    PROTECTED,
    UNKNOWN
}

/** Immutable screen coordinates; avoids retaining mutable Android Rect objects. */
internal data class InteractionBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val isValid: Boolean
        get() = right > left && bottom > top
}

/**
 * A short-lived identity snapshot for one Accessibility editor.
 *
 * The generation is supplied by the service lifecycle owner. A target is never
 * considered the same after a window/focus generation change, even if its view
 * ID and coordinates happen to be reused.
 */
internal data class InteractionTargetSnapshot(
    val packageName: String,
    val windowId: Int?,
    val viewIdResourceName: String?,
    val className: String,
    val bounds: InteractionBounds?,
    val generation: Long
) {
    val isIdentifiable: Boolean
        get() = packageName.isNotBlank() &&
            generation >= 0L &&
            (
                !viewIdResourceName.isNullOrBlank() ||
                    (bounds?.isValid == true && className.isNotBlank())
                )

    fun identifiesSameTarget(other: InteractionTargetSnapshot?): Boolean {
        if (other == null || !isIdentifiable || !other.isIdentifiable) return false
        val hasStableViewId = !viewIdResourceName.isNullOrBlank() &&
            !other.viewIdResourceName.isNullOrBlank()
        val sameNodeIdentity = if (hasStableViewId) {
            viewIdResourceName == other.viewIdResourceName
        } else {
            viewIdResourceName.isNullOrBlank() &&
                other.viewIdResourceName.isNullOrBlank() &&
                bounds == other.bounds
        }
        return packageName == other.packageName &&
            windowId == other.windowId &&
            sameNodeIdentity &&
            className == other.className &&
            generation == other.generation
    }
}

/**
 * Live, non-content field capabilities. Unknown sensitivity fails closed.
 * supportedActions is descriptive evidence, not permission to send/submit.
 */
internal data class InteractionFieldCapabilities(
    val editable: Boolean,
    val focused: Boolean,
    val visible: Boolean,
    val enabled: Boolean,
    val multiline: Boolean,
    val supportsSelection: Boolean,
    val sensitivity: InteractionFieldSensitivity,
    val supportedActions: Set<UniversalInteractionAction>
) {
    fun canAccept(action: UniversalInteractionAction): Boolean =
        editable &&
            focused &&
            visible &&
            enabled &&
            sensitivity == InteractionFieldSensitivity.NORMAL &&
            action in supportedActions &&
            action !in setOf(
                UniversalInteractionAction.SEND,
                UniversalInteractionAction.SUBMIT,
                UniversalInteractionAction.NAVIGATE
            )
}

/** Result metadata contains no user text, transcript, or field contents. */
internal data class UniversalInteractionResult(
    val action: UniversalInteractionAction,
    val outcome: ActionOutcome,
    val route: UniversalInputRoute,
    val target: InteractionTargetSnapshot?,
    val evidenceSource: ActionEvidenceSource,
    val reasonCode: String
) {
    val isVerifiedSuccess: Boolean
        get() = outcome == ActionOutcome.VERIFIED_SUCCESS
}
