package com.sahab.assistant

/**
 * Enforces the durable-start boundary: execution is reachable only after the
 * RUNNING marker callback confirms that its write committed.
 */
internal object SahabAgentExecutionStartGate {
    fun <T> runAfterMarker(
        recordStarted: () -> Boolean,
        onRejected: () -> T,
        execute: () -> T
    ): T {
        val committed = try {
            recordStarted()
        } catch (_: Exception) {
            false
        }
        return if (committed) execute() else onRejected()
    }
}
