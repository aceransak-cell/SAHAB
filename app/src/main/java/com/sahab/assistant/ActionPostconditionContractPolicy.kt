package com.sahab.assistant

/**
 * Action-specific evidence contract. A generic screen change cannot prove a
 * text edit, clipboard copy, search result, app launch, or URL navigation.
 * This policy carries only evidence categories and never user content.
 */
internal object ActionPostconditionContractPolicy {
    fun accepts(
        action: UniversalInteractionAction,
        evidence: ActionEvidenceSource
    ): Boolean = evidence in requiredEvidence(action)

    fun requiredEvidence(action: UniversalInteractionAction): Set<ActionEvidenceSource> =
        when (action) {
            UniversalInteractionAction.WRITE,
            UniversalInteractionAction.REPLACE,
            UniversalInteractionAction.APPEND,
            UniversalInteractionAction.INSERT,
            UniversalInteractionAction.STRUCTURED_INPUT ->
                setOf(ActionEvidenceSource.FOCUSED_TEXT)

            UniversalInteractionAction.COPY ->
                setOf(ActionEvidenceSource.CLIPBOARD)

            UniversalInteractionAction.SEARCH ->
                setOf(ActionEvidenceSource.SEARCH_RESULTS)

            UniversalInteractionAction.OPEN_APP ->
                setOf(ActionEvidenceSource.FOREGROUND_PACKAGE)

            UniversalInteractionAction.OPEN_URL ->
                setOf(ActionEvidenceSource.WEB_URL)

            UniversalInteractionAction.SEND,
            UniversalInteractionAction.SUBMIT ->
                setOf(ActionEvidenceSource.VISIBLE_SCREEN_TEXT)

            UniversalInteractionAction.CLICK,
            UniversalInteractionAction.LONG_PRESS,
            UniversalInteractionAction.DRAG,
            UniversalInteractionAction.SCROLL,
            UniversalInteractionAction.SELECT,
            UniversalInteractionAction.DELETE,
            UniversalInteractionAction.FORMAT,
            UniversalInteractionAction.UNDO,
            UniversalInteractionAction.NAVIGATE,
            UniversalInteractionAction.MEDIA_CONTROL,
            UniversalInteractionAction.CUSTOM_ACTION ->
                setOf(
                    ActionEvidenceSource.SCREEN_SIGNATURE,
                    ActionEvidenceSource.ACCESSIBILITY_SCREEN_CHANGE
                )
        }
}
