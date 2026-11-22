package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskExecutionStateTest {
    @Test
    fun rejectsEmptyPlansWithoutEnteringRunningState() {
        val state = TaskExecutionState()
        assertFalse(state.start(0))
        assertEquals(TaskExecutionState.Phase.IDLE, state.snapshot().phase)
        assertEquals(0, state.snapshot().totalSteps)
    }

    @Test
    fun tracksCheckpointsAndCompletion() {
        val state = TaskExecutionState()
        assertTrue(state.start(3))
        state.checkpoint(2)
        assertEquals(2, state.snapshot().currentStep)
        state.complete()
        assertEquals(TaskExecutionState.Phase.COMPLETED, state.snapshot().phase)
    }

    @Test
    fun cancellationPreventsCompletionFromOverwritingState() {
        val state = TaskExecutionState()
        state.start(2)
        state.cancel()
        state.complete()
        assertEquals(TaskExecutionState.Phase.CANCELLED, state.snapshot().phase)
    }

    @Test
    fun cancelledTaskCannotBeResumedRetriedOrAdvancedByLateCallbacks() {
        val state = TaskExecutionState()
        assertTrue(state.start(3))
        state.waiting()
        state.cancel()

        state.resumed()
        state.checkpoint(2)

        assertEquals(TaskExecutionState.Phase.CANCELLED, state.snapshot().phase)
        assertEquals(0, state.snapshot().currentStep)
        assertFalse(state.retry(3))
    }

    @Test
    fun terminalTaskCanStartFreshWithoutInheritingOldRetryOrCheckpointState() {
        val state = TaskExecutionState()
        assertTrue(state.start(3))
        assertTrue(state.retry(2))
        state.checkpoint(2)
        state.cancel()

        assertTrue(state.start(1))

        assertEquals(
            TaskExecutionState.Snapshot(TaskExecutionState.Phase.RUNNING, 0, 1, 0),
            state.snapshot()
        )
    }

    @Test
    fun retriesAreBounded() {
        val state = TaskExecutionState()
        state.start(1)
        assertTrue(state.retry(2))
        assertTrue(state.retry(2))
        assertFalse(state.retry(2))
        assertEquals(2, state.snapshot().retryCount)
    }
}
