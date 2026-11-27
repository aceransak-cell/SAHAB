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
    WEB_URL,
    ACCESSIBILITY_SCREEN_CHANGE,
    TARGET_STATE,
    ELEMENT_BOUNDS,
    SCROLL_POSITION,
    NAVIGATION_DESTINATION,
    CUSTOM_ACTION_STATE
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
    val reasonCode: String,
    val action: UniversalInteractionAction? = null,
    val actionAccepted: Boolean = false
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
     * Maps task evidence to durable learning without turning uncertainty into failure.
     * Only a verified success or verified failure is eligible for training.
     */
    fun learningOutcome(outcome: ActionOutcome): Boolean? = when (outcome) {
        ActionOutcome.VERIFIED_SUCCESS -> true
        ActionOutcome.VERIFIED_FAILURE -> false
        ActionOutcome.AMBIGUOUS, ActionOutcome.NOT_APPLICABLE -> null
    }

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
        reasonCode: String,
        action: UniversalInteractionAction? = null
    ): ActionVerificationResult {
        val evidenceContractSatisfied = action == null ||
            ActionPostconditionContractPolicy.accepts(action, evidenceSource)
        val outcome = when {
            !actionAccepted -> ActionOutcome.VERIFIED_FAILURE
            !evidenceFresh -> ActionOutcome.AMBIGUOUS
            postconditionVerified == true && !evidenceContractSatisfied -> ActionOutcome.AMBIGUOUS
            postconditionVerified == true -> ActionOutcome.VERIFIED_SUCCESS
            postconditionVerified == false -> ActionOutcome.VERIFIED_FAILURE
            else -> ActionOutcome.AMBIGUOUS
        }
        return ActionVerificationResult(
            outcome = outcome,
            evidenceSource = if (actionAccepted && evidenceContractSatisfied) evidenceSource
                else ActionEvidenceSource.NONE,
            reasonCode = if (
                actionAccepted && evidenceFresh && postconditionVerified == true &&
                !evidenceContractSatisfied
            ) "ACTION_POSTCONDITION_EVIDENCE_MISMATCH" else reasonCode,
            action = action,
            actionAccepted = actionAccepted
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
            focusedText == lastTypedText
    }

    /**
     * A Send click is only a dispatch acknowledgement. Without a fresh,
     * action-specific UI postcondition it must remain ambiguous; this result
     * deliberately makes no claim about server acceptance or delivery.
     */
    fun messageSendDispatchResult(actionAccepted: Boolean): ActionVerificationResult =
        classify(
            actionAccepted = actionAccepted,
            postconditionVerified = null,
            evidenceFresh = false,
            evidenceSource = ActionEvidenceSource.NONE,
            reasonCode = if (actionAccepted) {
                "MESSAGE_SEND_DISPATCH_ACCEPTED_AWAITING_POSTCONDITION"
            } else {
                "MESSAGE_SEND_DISPATCH_REJECTED"
            },
            action = UniversalInteractionAction.SEND
        )

    /**
     * Verifies only a newly visible message-like UI element after a send
     * dispatch. The message body is compared transiently by the caller and is
     * never retained in this policy. This is UI evidence, not delivery proof.
     */
    fun messageSendPostconditionVerified(
        expectedPackage: String,
        beforePackage: String?,
        afterPackage: String?,
        beforeWindowId: Int?,
        afterWindowId: Int?,
        afterSignature: String?,
        beforeTextMatchCount: Int?,
        afterTextMatchCount: Int?,
        composerCleared: Boolean
    ): Boolean =
        expectedPackage.isNotBlank() &&
            beforePackage == expectedPackage &&
            afterPackage == expectedPackage &&
            beforeWindowId != null &&
            afterWindowId == beforeWindowId &&
            !afterSignature.isNullOrBlank() &&
            beforeTextMatchCount != null &&
            beforeTextMatchCount >= 0 &&
            afterTextMatchCount != null &&
            afterTextMatchCount > beforeTextMatchCount &&
            composerCleared

    fun messageSendVerified(
        beforeSignature: String?,
        afterSignature: String?,
        textToVerify: String,
        textAppearedOnScreen: Boolean,
        composerCleared: Boolean,
        textAlreadyVisibleBefore: Boolean = false
    ): Boolean {
        val signatureChanged = !beforeSignature.isNullOrBlank() &&
            !afterSignature.isNullOrBlank() &&
            afterSignature != beforeSignature
        // Text may still be sitting in the composer after a rejected send.
        // Require the composer to clear as independent evidence before
        // treating its continued screen presence as a sent message.
        return signatureChanged && textToVerify.isNotBlank() &&
            !textAlreadyVisibleBefore && textAppearedOnScreen && composerCleared
    }

    fun searchResultsVerified(
        submitted: Boolean,
        beforeResults: List<String>,
        afterResults: List<String>
    ): Boolean =
        submitted && afterResults.any { it.isNotBlank() } && beforeResults != afterResults

    fun webNavigationVerified(
        openAccepted: Boolean,
        externalWindowVisible: Boolean,
        beforeUrl: String?,
        afterUrl: String?,
        requestedUrl: String,
        beforeScreenSignature: String?,
        afterScreenSignature: String?
    ): Boolean {
        if (!openAccepted || !externalWindowVisible ||
            afterUrl.isNullOrBlank() || requestedUrl.isBlank()
        ) return false

        fun parsed(url: String): java.net.URI? =
            runCatching { java.net.URI(url) }.getOrNull()
        fun normalizedHost(uri: java.net.URI): String? =
            uri.host?.lowercase()?.removePrefix("www.")
        fun normalizedPath(uri: java.net.URI): String =
            uri.path.orEmpty().ifBlank { "/" }.trimEnd('/').ifBlank { "/" }
        fun matchesDestination(url: String): Boolean {
            val visible = parsed(url) ?: return false
            val requested = parsed(requestedUrl) ?: return false
            val sameHost = normalizedHost(visible) != null &&
                normalizedHost(visible) == normalizedHost(requested)
            val requestedScheme = requested.scheme?.lowercase() ?: return false
            if (requestedScheme !in setOf("http", "https")) return false
            val sameScheme = visible.scheme?.lowercase() == requestedScheme
            fun effectivePort(uri: java.net.URI): Int = when {
                uri.port >= 0 -> uri.port
                uri.scheme.equals("https", ignoreCase = true) -> 443
                uri.scheme.equals("http", ignoreCase = true) -> 80
                else -> -1
            }
            val samePort = effectivePort(visible) == effectivePort(requested)
            val samePath = normalizedPath(visible) == normalizedPath(requested)
            val sameQuery = visible.rawQuery == requested.rawQuery
            val sameFragment = visible.rawFragment == requested.rawFragment
            return sameHost && sameScheme && samePort && samePath &&
                sameQuery && sameFragment
        }

        val destinationMatches = matchesDestination(afterUrl)
        if (!destinationMatches) return false
        val alreadyAtRequestedUrl = !beforeUrl.isNullOrBlank() &&
            matchesDestination(beforeUrl)
        val screenChanged = !beforeScreenSignature.isNullOrBlank() &&
            !afterScreenSignature.isNullOrBlank() &&
            beforeScreenSignature != afterScreenSignature
        return alreadyAtRequestedUrl || (afterUrl != beforeUrl && screenChanged)
    }
}
