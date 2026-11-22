package com.sahab.assistant

/**
 * Evidence sources accepted by the shared task-action verification contract.
 * These values describe evidence types, never user content.
 */
internal enum class ActionEvidenceSource {
    NONE,
    FOCUSED_TEXT,
    CLIPBOARD,
    SCREEN_SIGNATURE,
    VISIBLE_SCREEN_TEXT,
    SEARCH_RESULTS,
    FOREGROUND_PACKAGE,
    ACCESSIBILITY_SCREEN_CHANGE
}

/**
 * A consistent outcome for an action after its postcondition is inspected.
 *
 * VERIFIED_SUCCESS: fresh evidence proves the requested postcondition.
 * VERIFIED_FAILURE: the action was rejected or fresh evidence disproves it.
 * AMBIGUOUS: the action may have happened, but evidence is missing/stale/inconclusive.
 */
internal enum class ActionOutcome {
    VERIFIED_SUCCESS,
    VERIFIED_FAILURE,
    AMBIGUOUS,
    NOT_APPLICABLE
}

internal data class ActionVerificationResult(
    val outcome: ActionOutcome,
    val evidenceSource: ActionEvidenceSource,
    val reasonCode: String
) {
    val isVerifiedSuccess: Boolean
        get() = outcome == ActionOutcome.VERIFIED_SUCCESS
}

/**
 * Pure verification rules for task actions.
 *
 * This component evaluates observed evidence only; it never performs an
 * accessibility action, retries an action, or changes task state.
 */
internal object VoiceTaskActionVerifier {

    /**
     * Classifies a completed action consistently across task handlers.
     *
     * A rejected action is a verified failure. Once an action is accepted,
     * a missing or stale observation is ambiguous rather than a failure or
     * success. Callers must pass only evidence collected after the action.
     */
    fun classify(
        actionAccepted: Boolean,
        postconditionVerified: Boolean?,
        evidenceFresh: Boolean,
        evidenceSource: ActionEvidenceSource,
        reasonCode: String
    ): ActionVerificationResult {
        val outcome = when {
            !actionAccepted -> ActionOutcome.VERIFIED_FAILURE
            !evidenceFresh -> ActionOutcome.AMBIGUOUS
            postconditionVerified == true -> ActionOutcome.VERIFIED_SUCCESS
            postconditionVerified == false -> ActionOutcome.VERIFIED_FAILURE
            else -> ActionOutcome.AMBIGUOUS
        }
        return ActionVerificationResult(
            outcome = outcome,
            evidenceSource = if (actionAccepted) evidenceSource else ActionEvidenceSource.NONE,
            reasonCode = reasonCode
        )
    }

    fun typedTextMatches(
        expectedText: String,
        actualText: String?,
        expectedPackage: String,
        actualPackage: String?
    ): Boolean {
        return expectedPackage == actualPackage &&
            actualText.orEmpty().trim() == expectedText.trim()
    }

    fun canSendTypedMessage(
        lastTypedText: String,
        lastTypedPackage: String,
        currentPackage: String,
        focusedText: String
    ): Boolean {
        return lastTypedText.isNotBlank() &&
            lastTypedPackage.isNotBlank() &&
            currentPackage.isNotBlank() &&
            currentPackage == lastTypedPackage &&
            focusedText.isNotBlank() &&
            focusedText == lastTypedText.trim()
    }

    fun messageSendVerified(
        beforeSignature: String?,
        afterSignature: String?,
        textToVerify: String,
        textAppearedOnScreen: Boolean
    ): Boolean {
        val signatureChanged = afterSignature != null && afterSignature != beforeSignature
        return signatureChanged && textToVerify.isNotBlank() && textAppearedOnScreen
    }

    fun searchResultsVerified(submitted: Boolean, visibleResultCount: Int): Boolean =
        submitted && visibleResultCount > 0
}
