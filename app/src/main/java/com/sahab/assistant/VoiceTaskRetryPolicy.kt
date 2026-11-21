package com.sahab.assistant

/**
 * Centralizes bounded retry-budget decisions for planned task execution.
 *
 * State transitions and delayed scheduling remain at the call site so each
 * existing action preserves its exact status-update and waiting order.
 */
internal object VoiceTaskRetryPolicy {
    /** Consumes one retry only when the task is active and budget remains. */
    fun allowRetry(taskState: TaskExecutionState, maxRetries: Int): Boolean =
        taskState.retry(maxRetries)
}
