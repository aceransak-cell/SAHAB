package com.sahab.assistant

/**
 * Pure verification rules for task actions.
 *
 * This component evaluates observed evidence only; it never performs an
 * accessibility action, retries an action, or changes task state.
 */
internal object VoiceTaskActionVerifier {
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
