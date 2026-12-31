package com.sahab.assistant

/** Shared lifecycle rules for in-memory execution and the encrypted durable task queue. */
internal enum class SahabAgentTaskState {
    CREATED, QUEUED, PLANNED, WAITING_FOR_APPROVAL, RUNNING, NEEDS_USER_INPUT,
    SUCCEEDED, FAILED, BLOCKED, CANCELLED, EXPIRED, REJECTED
}

/** Single source of truth for legal task-state transitions. */
internal object SahabAgentTaskLifecycle {
    private val terminalStates = setOf(
        SahabAgentTaskState.SUCCEEDED, SahabAgentTaskState.FAILED,
        SahabAgentTaskState.BLOCKED, SahabAgentTaskState.CANCELLED,
        SahabAgentTaskState.EXPIRED, SahabAgentTaskState.REJECTED
    )

    private val transitions: Map<SahabAgentTaskState, Set<SahabAgentTaskState>> = mapOf(
        SahabAgentTaskState.CREATED to setOf(
            SahabAgentTaskState.QUEUED, SahabAgentTaskState.REJECTED,
            SahabAgentTaskState.EXPIRED, SahabAgentTaskState.CANCELLED
        ),
        SahabAgentTaskState.QUEUED to setOf(
            SahabAgentTaskState.PLANNED, SahabAgentTaskState.WAITING_FOR_APPROVAL,
            SahabAgentTaskState.RUNNING, SahabAgentTaskState.FAILED,
            SahabAgentTaskState.BLOCKED, SahabAgentTaskState.EXPIRED,
            SahabAgentTaskState.CANCELLED
        ),
        SahabAgentTaskState.PLANNED to setOf(
            SahabAgentTaskState.WAITING_FOR_APPROVAL, SahabAgentTaskState.RUNNING,
            SahabAgentTaskState.FAILED, SahabAgentTaskState.BLOCKED,
            SahabAgentTaskState.EXPIRED, SahabAgentTaskState.CANCELLED
        ),
        SahabAgentTaskState.WAITING_FOR_APPROVAL to setOf(
            SahabAgentTaskState.RUNNING, SahabAgentTaskState.BLOCKED,
            SahabAgentTaskState.EXPIRED, SahabAgentTaskState.CANCELLED
        ),
        SahabAgentTaskState.RUNNING to setOf(
            SahabAgentTaskState.SUCCEEDED, SahabAgentTaskState.NEEDS_USER_INPUT,
            SahabAgentTaskState.FAILED, SahabAgentTaskState.BLOCKED,
            SahabAgentTaskState.CANCELLED, SahabAgentTaskState.EXPIRED
        ),
        SahabAgentTaskState.NEEDS_USER_INPUT to setOf(
            SahabAgentTaskState.QUEUED, SahabAgentTaskState.EXPIRED,
            SahabAgentTaskState.CANCELLED
        )
    )

    fun canTransition(from: SahabAgentTaskState, to: SahabAgentTaskState): Boolean =
        to in transitions[from].orEmpty()

    fun allowedNextStates(from: SahabAgentTaskState): Set<SahabAgentTaskState> =
        transitions[from].orEmpty()

    fun isTerminal(state: SahabAgentTaskState): Boolean = state in terminalStates
}
