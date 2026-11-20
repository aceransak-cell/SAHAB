package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecognitionLifecycleTest {
    @Test
    fun rejectsDuplicateStartsUntilTheCurrentSessionFinishes() {
        val lifecycle = RecognitionLifecycle()
        lifecycle.activate()
        assertTrue(lifecycle.beginSession())
        assertFalse(lifecycle.beginSession())
        lifecycle.markListening()
        lifecycle.markFinalizing()
        lifecycle.markCompleted()
        assertTrue(lifecycle.beginSession())
    }

    @Test
    fun errorBackoffCanStartANewSession() {
        val lifecycle = RecognitionLifecycle()
        lifecycle.activate()
        assertTrue(lifecycle.beginSession())
        lifecycle.markBackoff()
        assertEquals(RecognitionLifecycle.Phase.BACKOFF, lifecycle.snapshot())
        assertTrue(lifecycle.beginSession())
    }

    @Test
    fun speechOutputBlocksRecognitionUntilItCompletes() {
        val lifecycle = RecognitionLifecycle()
        lifecycle.activate()
        lifecycle.markSpeaking()
        assertFalse(lifecycle.beginSession())
        lifecycle.resumeAfterSpeech()
        assertTrue(lifecycle.beginSession())
    }

    @Test
    fun stopIsTerminalUntilExplicitReactivation() {
        val lifecycle = RecognitionLifecycle()
        lifecycle.activate()
        assertTrue(lifecycle.beginSession())
        lifecycle.stop()
        assertEquals(RecognitionLifecycle.Phase.STOPPED, lifecycle.snapshot())
        assertFalse(lifecycle.beginSession())
        lifecycle.activate()
        assertTrue(lifecycle.beginSession())
    }
}
