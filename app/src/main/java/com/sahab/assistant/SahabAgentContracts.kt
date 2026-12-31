package com.sahab.assistant

import java.util.concurrent.atomic.AtomicInteger

internal enum class SahabAgentId { COORDINATOR, DEVICE, RESEARCH, VISION, KNOWLEDGE, DOCUMENTS, CONTENT }
internal enum class SahabAgentTaskKind { DEVICE_TASK, WEB_RESEARCH, IMAGE_UNDERSTANDING, SCREEN_UNDERSTANDING, KNOWLEDGE_RETRIEVAL, DOCUMENT_READING, CONTENT_PRODUCTION, UNKNOWN }
internal enum class SahabAgentOutcome { COMPLETED, NEEDS_USER_INPUT, UNSUPPORTED, FAILED, BLOCKED }

internal data class SahabAgentTask(
    val kind: SahabAgentTaskKind,
    val objective: String,
    val target: String? = null,
    val requestedAtMillis: Long = System.currentTimeMillis(),
    val upstreamEvidence: List<SahabAgentEvidence> = emptyList()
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

/**
 * Cooperative cancellation and deadline context passed to executable agents.
 * Before dispatch, ensureActive enforces cancellation, interruption, and deadline.
 * After the atomic dispatch transition, it intentionally permits bounded
 * postcondition collection so teardown cannot erase an already-started action's receipt.
 */
internal class SahabAgentExecutionContext(
    val taskId: String,
    val correlationId: String,
    val deadlineAtMillis: Long,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val executionPhase = AtomicInteger(PHASE_ACTIVE)

    /**
     * Cancellation only wins before an external side effect begins. Once the
     * dispatch boundary is crossed, the agent must be allowed to collect its
     * bounded postcondition result instead of being interrupted mid-action.
     */
    fun cancel() {
        executionPhase.compareAndSet(PHASE_ACTIVE, PHASE_CANCELLED_BEFORE_DISPATCH)
    }

    fun isCancelled(): Boolean =
        executionPhase.get() == PHASE_CANCELLED_BEFORE_DISPATCH

    fun markSideEffectDispatched(): Boolean =
        executionPhase.compareAndSet(PHASE_ACTIVE, PHASE_DISPATCHED)

    fun hasSideEffectBeenDispatched(): Boolean =
        executionPhase.get() == PHASE_DISPATCHED

    fun ensureActive() {
        when (executionPhase.get()) {
            PHASE_CANCELLED_BEFORE_DISPATCH ->
                error("AGENT_EXECUTION_CANCELLED")
            PHASE_DISPATCHED -> return
        }
        check(!Thread.currentThread().isInterrupted) { "AGENT_EXECUTION_INTERRUPTED" }
        check(clock() < deadlineAtMillis) { "AGENT_EXECUTION_DEADLINE_EXCEEDED" }
    }

    private companion object {
        const val PHASE_ACTIVE = 0
        const val PHASE_CANCELLED_BEFORE_DISPATCH = 1
        const val PHASE_DISPATCHED = 2
    }
}

internal interface SahabAgent {
    val id: SahabAgentId
    fun supports(kind: SahabAgentTaskKind): Boolean
    fun describe(task: SahabAgentTask): SahabAgentResult

    /** Existing descriptive agents remain source-compatible but cannot execute until adapted. */
    fun execute(task: SahabAgentTask, context: SahabAgentExecutionContext): SahabAgentResult =
        SahabAgentResult(
            agentId = id,
            outcome = SahabAgentOutcome.UNSUPPORTED,
            summary = "No executable adapter is registered for this agent."
        )
}

/** Model output is never an authorization token for Android side effects. */
internal object SahabAgentSafetyBoundary {
    fun mayExecuteAndroidAction(result: SahabAgentResult): Boolean = false
    fun canPromoteLearning(outcome: SahabAgentOutcome, hasFreshPostconditionEvidence: Boolean,
        containsPrivatePayload: Boolean): Boolean =
        outcome == SahabAgentOutcome.COMPLETED && hasFreshPostconditionEvidence && !containsPrivatePayload
}
