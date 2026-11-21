package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class RecognitionRetryPolicyTest {
    @Test
    fun languageModelRetriesAreLimitedAndBackedOff() {
        assertEquals(3, RecognitionRetryPolicy.MAX_LANGUAGE_UNAVAILABLE_FAILURES)
        assertEquals(4_000L, RecognitionRetryPolicy.languageUnavailableDelayMs(1))
        assertEquals(10_000L, RecognitionRetryPolicy.languageUnavailableDelayMs(2))
        assertEquals(10_000L, RecognitionRetryPolicy.languageUnavailableDelayMs(3))
    }

    @Test
    fun startupBackoffIsBounded() {
        assertEquals(2_000L, RecognitionRetryPolicy.startupDelayMs(1))
        assertEquals(5_000L, RecognitionRetryPolicy.startupDelayMs(2))
        assertEquals(30_000L, RecognitionRetryPolicy.startupDelayMs(5))
        assertEquals(30_000L, RecognitionRetryPolicy.startupDelayMs(99))
    }

    @Test
    fun watchdogRecoveryBackoffIsBounded() {
        assertEquals(1_000L, RecognitionRetryPolicy.watchdogDelayMs(1))
        assertEquals(3_000L, RecognitionRetryPolicy.watchdogDelayMs(2))
        assertEquals(30_000L, RecognitionRetryPolicy.watchdogDelayMs(5))
        assertEquals(30_000L, RecognitionRetryPolicy.watchdogDelayMs(99))
    }

    @Test
    fun invalidAttemptNumbersUseTheFirstSafeDelay() {
        assertEquals(2_000L, RecognitionRetryPolicy.startupDelayMs(0))
        assertEquals(1_000L, RecognitionRetryPolicy.watchdogDelayMs(-1))
        assertEquals(4_000L, RecognitionRetryPolicy.languageUnavailableDelayMs(0))
    }
}
