package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTaskRetryPolicyTest {
    @Test
    fun beginsRetryAndMovesTaskToWaiting() {
        val state = TaskExecutionState()
        assertTrue(state.start(2))

        assertTrue(VoiceTaskRetryPolicy.beginRetry(state, 1))

        assertEquals(TaskExecutionState.Phase.WAITING, state.snapshot().phase)
        assertEquals(1, state.snapshot().retryCount)
    }

    @Test
    fun rejectsRetryWhenBudgetIsExhaustedWithoutChangingState() {
        val state = TaskExecutionState()
        assertTrue(state.start(1))
        assertTrue(VoiceTaskRetryPolicy.beginRetry(state, 1))
        val before = state.snapshot()

        assertFalse(VoiceTaskRetryPolicy.beginRetry(state, 1))

        assertEquals(before, state.snapshot())
    }

    @Test
    fun rejectsRetryForInactiveTask() {
        val state = TaskExecutionState()

        assertFalse(VoiceTaskRetryPolicy.beginRetry(state, 2))

        assertEquals(TaskExecutionState.Phase.IDLE, state.snapshot().phase)
        assertEquals(0, state.snapshot().retryCount)
    }
}
