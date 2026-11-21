package com.sahab.assistant

/**
 * Centralizes the state transition required before a delayed task retry.
 *
 * Scheduling remains owned by the caller so existing delays, callback order,
 * and step progression stay unchanged.
 */
internal object VoiceTaskRetryPolicy {
    /**
     * Moves an active task into its retry state when budget remains.
     *
     * The order intentionally matches the executor's previous implementation:
     * consume one retry first, then mark the task as waiting.
     */
    fun beginRetry(taskState: TaskExecutionState, maxRetries: Int): Boolean {
        if (!taskState.retry(maxRetries)) return false
        taskState.waiting()
        return true
    }
}
