package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SahabDiagnosticsPolicyTest {
    @Test
    fun eventNamesAreRestrictedToFixedReasonCodes() {
        assertEquals("TASK_STARTED", SahabDiagnosticPolicy.eventName("TASK_STARTED"))
        assertEquals("OTHER", SahabDiagnosticPolicy.eventName("task started"))
        assertEquals("OTHER", SahabDiagnosticPolicy.eventName("x".repeat(33)))
        assertEquals("OTHER", SahabDiagnosticPolicy.eventName("screen_text"))
    }

    @Test
    fun retainedWindowAlwaysLeavesRoomForTheNewEvent() {
        assertEquals(0, SahabDiagnosticPolicy.retainedStart(0))
        assertEquals(0, SahabDiagnosticPolicy.retainedStart(99))
        assertEquals(1, SahabDiagnosticPolicy.retainedStart(100))
        assertEquals(101, SahabDiagnosticPolicy.retainedStart(200))
    }

    @Test
    fun requestedDisplayCountIsBounded() {
        assertEquals(1, SahabDiagnosticPolicy.displayLimit(Int.MIN_VALUE))
        assertEquals(30, SahabDiagnosticPolicy.displayLimit(30))
        assertEquals(100, SahabDiagnosticPolicy.displayLimit(Int.MAX_VALUE))
    }

    @Test
    fun eventEnvelopeRejectsInvalidTimestampAndNonBooleanOutcome() {
        assertFalse(SahabDiagnosticPolicy.isValidTimestamp(0L))
        assertFalse(SahabDiagnosticPolicy.isValidTimestamp(-1L))
        assertTrue(SahabDiagnosticPolicy.isValidTimestamp(1L))
        assertFalse(SahabDiagnosticPolicy.isValidSuccess("true"))
        assertFalse(SahabDiagnosticPolicy.isValidSuccess(1))
        assertTrue(SahabDiagnosticPolicy.isValidSuccess(true))
        assertTrue(SahabDiagnosticPolicy.isValidSuccess(false))
    }
}
