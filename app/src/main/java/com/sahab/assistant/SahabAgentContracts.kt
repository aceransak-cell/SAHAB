package com.sahab.assistant

internal enum class SahabAgentId { COORDINATOR, DEVICE, RESEARCH, VISION, KNOWLEDGE, DOCUMENTS, CONTENT }
internal enum class SahabAgentTaskKind { DEVICE_TASK, WEB_RESEARCH, IMAGE_UNDERSTANDING, KNOWLEDGE_RETRIEVAL, DOCUMENT_READING, CONTENT_PRODUCTION, UNKNOWN }
internal enum class SahabAgentOutcome { COMPLETED, NEEDS_USER_INPUT, UNSUPPORTED, FAILED, BLOCKED }

internal data class SahabAgentTask(
    val kind: SahabAgentTaskKind,
    val objective: String,
    val target: String? = null,
    val requestedAtMillis: Long = System.currentTimeMillis()
)
internal data class SahabAgentEvidence(
    val sourceId: String,
    val sourceUri: String? = null,
    val observedAtMillis: Long,
    val description: String
)
internal data class SahabAgentResult(
    val agentId: SahabAgentId,
    val outcome: SahabAgentOutcome,
    val summary: String,
    val evidence: List<SahabAgentEvidence> = emptyList(),
    val nextAction: String? = null
)
internal data class SahabAgentCapability(
    val id: SahabAgentId,
    val title: String,
    val responsibility: String,
    val state: State,
    val backingSystems: List<String>
) { internal enum class State { AVAILABLE, PARTIAL, PLANNED } }

internal interface SahabAgent {
    val id: SahabAgentId
    fun supports(kind: SahabAgentTaskKind): Boolean
    fun describe(task: SahabAgentTask): SahabAgentResult
}

/** Model output is never an authorization token for Android side effects. */
internal object SahabAgentSafetyBoundary {
    fun mayExecuteAndroidAction(result: SahabAgentResult): Boolean = false
    fun canPromoteLearning(outcome: SahabAgentOutcome, hasFreshPostconditionEvidence: Boolean,
        containsPrivatePayload: Boolean): Boolean =
        outcome == SahabAgentOutcome.COMPLETED && hasFreshPostconditionEvidence && !containsPrivatePayload
}
