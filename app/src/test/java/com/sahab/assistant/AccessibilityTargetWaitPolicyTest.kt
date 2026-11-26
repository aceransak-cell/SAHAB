package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class AccessibilityTargetWaitPolicyTest {
    @Test
    fun timeoutIsClampedToFiniteSafeBounds() {
        assertEquals(AccessibilityTargetWaitPolicy.MIN_TIMEOUT_MILLIS,
            AccessibilityTargetWaitPolicy.timeoutMillis(0L))
        assertEquals(1_500L, AccessibilityTargetWaitPolicy.timeoutMillis(1_500L))
        assertEquals(AccessibilityTargetWaitPolicy.MAX_TIMEOUT_MILLIS,
            AccessibilityTargetWaitPolicy.timeoutMillis(Long.MAX_VALUE))
    }

    @Test
    fun pollingIntervalCannotBecomeABusyLoopOrLongBlindWait() {
        assertEquals(AccessibilityTargetWaitPolicy.MIN_POLL_INTERVAL_MILLIS,
            AccessibilityTargetWaitPolicy.pollIntervalMillis(0L))
        assertEquals(150L, AccessibilityTargetWaitPolicy.pollIntervalMillis(150L))
        assertEquals(AccessibilityTargetWaitPolicy.MAX_POLL_INTERVAL_MILLIS,
            AccessibilityTargetWaitPolicy.pollIntervalMillis(Long.MAX_VALUE))
    }

    @Test
    fun targetWaitStaysInsideThePinnedApplication() {
        assertEquals(true,
            AccessibilityTargetWaitPolicy.matchesExpectedPackage("com.example.app", "com.example.app"))
        assertEquals(false,
            AccessibilityTargetWaitPolicy.matchesExpectedPackage("com.example.app", "com.other.app"))
        assertEquals(true,
            AccessibilityTargetWaitPolicy.matchesExpectedPackage(null, "com.example.app"))
        assertEquals(true,
            AccessibilityTargetWaitPolicy.matchesExpectedPackage(" ", "com.example.app"))
    }
}
