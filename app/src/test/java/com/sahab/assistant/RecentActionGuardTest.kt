package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentActionGuardTest {
    @Test fun blocksSameActionWithinWindow() {
        RecentActionGuard.clear()
        assertTrue(RecentActionGuard.allow("SEND|app|message", 1_000L, 3_000L))
        assertFalse(RecentActionGuard.allow("SEND|app|message", 2_000L, 3_000L))
    }

    @Test fun allowsDifferentPayloadOrExpiredWindow() {
        RecentActionGuard.clear()
        assertTrue(RecentActionGuard.allow("SEND|app|first", 1_000L, 3_000L))
        assertTrue(RecentActionGuard.allow("SEND|app|second", 1_500L, 3_000L))
        assertTrue(RecentActionGuard.allow("SEND|app|first", 5_000L, 3_000L))
    }

    @Test fun clearResetsTheGuard() {
        RecentActionGuard.clear()
        assertTrue(RecentActionGuard.allow("SEND|app", 1_000L))
        RecentActionGuard.clear()
        assertTrue(RecentActionGuard.allow("SEND|app", 1_100L))
    }
}
