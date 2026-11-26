package com.sahab.assistant

/**
 * Bounds live accessibility-target polling so a missing control cannot create
 * an unbounded wait or a tight main-thread loop.
 */
internal object AccessibilityTargetWaitPolicy {
    const val DEFAULT_TIMEOUT_MILLIS = 3_000L
    const val DEFAULT_POLL_INTERVAL_MILLIS = 120L
    const val MIN_TIMEOUT_MILLIS = 250L
    const val MAX_TIMEOUT_MILLIS = 10_000L
    const val MIN_POLL_INTERVAL_MILLIS = 50L
    const val MAX_POLL_INTERVAL_MILLIS = 500L

    fun timeoutMillis(requested: Long): Long =
        requested.coerceIn(MIN_TIMEOUT_MILLIS, MAX_TIMEOUT_MILLIS)

    fun pollIntervalMillis(requested: Long): Long =
        requested.coerceIn(MIN_POLL_INTERVAL_MILLIS, MAX_POLL_INTERVAL_MILLIS)

    fun matchesExpectedPackage(expected: String?, actual: String?): Boolean {
        val pinned = expected?.takeIf { it.isNotBlank() } ?: return true
        return actual == pinned
    }
}
