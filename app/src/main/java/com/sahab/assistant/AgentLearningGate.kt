package com.sahab.assistant

/** Only fresh, verified and privacy-minimized outcomes can influence reusable skill memory. */
internal object AgentLearningGate {
    enum class EvidenceState { VERIFIED_SUCCESS, VERIFIED_FAILURE, AMBIGUOUS, INTERRUPTED }
    data class Decision(val accepted: Boolean, val reasonCode: String)

    fun evaluate(state: EvidenceState, freshPostcondition: Boolean,
        appIdentityKnown: Boolean, privatePayloadPresent: Boolean): Decision {
        if (privatePayloadPresent) return Decision(false, "PRIVATE_PAYLOAD_PRESENT")
        if (!appIdentityKnown) return Decision(false, "APP_IDENTITY_UNKNOWN")
        if (!freshPostcondition) return Decision(false, "POSTCONDITION_NOT_FRESH")
        return when (state) {
            EvidenceState.VERIFIED_SUCCESS -> Decision(true, "VERIFIED_SUCCESS")
            EvidenceState.VERIFIED_FAILURE -> Decision(false, "FAILURE_NOT_PROMOTED")
            EvidenceState.AMBIGUOUS -> Decision(false, "AMBIGUOUS_NOT_PROMOTED")
            EvidenceState.INTERRUPTED -> Decision(false, "INTERRUPTED_NOT_PROMOTED")
        }
    }
}
