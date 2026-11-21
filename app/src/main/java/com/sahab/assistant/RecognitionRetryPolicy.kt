package com.sahab.assistant

/**
 * Deterministic retry limits for Android SpeechRecognizer recovery.
 *
 * Kept separate from the Service so timing and stop conditions can be tested
 * without a microphone, Android speech provider, or device-specific services.
 */
internal object RecognitionRetryPolicy {
    const val MAX_LANGUAGE_UNAVAILABLE_FAILURES = 3

    private val startupBackoffMs = longArrayOf(2_000L, 5_000L, 10_000L, 20_000L, 30_000L)
    private val watchdogBackoffMs = longArrayOf(1_000L, 3_000L, 8_000L, 15_000L, 30_000L)

    fun languageUnavailableDelayMs(failureCount: Int): Long =
        when (failureCount.coerceAtLeast(1)) {
            1 -> 4_000L
            else -> 10_000L
        }

    fun startupDelayMs(failureCount: Int): Long =
        startupBackoffMs[boundedIndex(failureCount, startupBackoffMs.size)]

    fun watchdogDelayMs(timeoutCount: Int): Long =
        watchdogBackoffMs[boundedIndex(timeoutCount, watchdogBackoffMs.size)]

    private fun boundedIndex(attempt: Int, size: Int): Int =
        (attempt.coerceAtLeast(1) - 1).coerceAtMost(size - 1)
}
