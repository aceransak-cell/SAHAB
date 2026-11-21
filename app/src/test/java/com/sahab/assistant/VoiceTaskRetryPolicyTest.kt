package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTaskRetryPolicyTest {
    @Test
    fun consumesRetryBudgetWithoutChangingWaitingOrder() {
        val state = TaskExecutionState()
        assertTrue(state.start(2))

        assertTrue(VoiceTaskRetryPolicy.allowRetry(state, 1))

        assertEquals(TaskExecutionState.Phase.RUNNING, state.snapshot().phase)
        assertEquals(1, state.snapshot().retryCount)
    }

    @Test
    fun rejectsRetryWhenBudgetIsExhaustedWithoutChangingState() {
        val state = TaskExecutionState()
        assertTrue(state.start(1))
        assertTrue(VoiceTaskRetryPolicy.allowRetry(state, 1))
        val before = state.snapshot()

        assertFalse(VoiceTaskRetryPolicy.allowRetry(state, 1))

        assertEquals(before, state.snapshot())
    }

    @Test
    fun rejectsRetryForInactiveTask() {
        val state = TaskExecutionState()

        assertFalse(VoiceTaskRetryPolicy.allowRetry(state, 2))

        assertEquals(TaskExecutionState.Phase.IDLE, state.snapshot().phase)
        assertEquals(0, state.snapshot().retryCount)
    }
}
