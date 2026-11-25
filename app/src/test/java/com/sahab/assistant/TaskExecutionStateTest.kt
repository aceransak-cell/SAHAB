package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun interruptedCheckpointMetadataIsBoundedAndPrivacyLimited() {
        val record = TaskCheckpointStore.decodeInterrupted(
            active = true,
            step = 9,
            totalSteps = 3,
            startedAt = -10L,
            packageName = "com.example.app".repeat(20)
        )

        assertEquals(
            TaskCheckpointStore.InterruptedTask(
                step = 3,
                totalSteps = 3,
                startedAt = 0L,
                packageName = "com.example.app".repeat(20).take(180)
            ),
            record
        )
    }

    @Test
    fun inactiveOrEmptyCheckpointMetadataIsNotRecovered() {
        assertNull(
            TaskCheckpointStore.decodeInterrupted(
                active = false,
                step = 1,
                totalSteps = 2,
                startedAt = 10L,
                packageName = "com.example.app"
            )
        )
        assertNull(
            TaskCheckpointStore.decodeInterrupted(
                active = true,
                step = 0,
                totalSteps = 0,
                startedAt = 10L,
                packageName = "com.example.app"
            )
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


class TaskForegroundPackageStateTest {
    @Test
    fun packageBindingIsTaskScopedAndClearedOnTerminalState() {
        val state = TaskExecutionState()
        assertTrue(state.start(2))
        assertTrue(state.bindExpectedPackage("com.example.first"))
        assertEquals("com.example.first", state.expectedPackage())

        state.bindExpectedPackage("com.example.second")
        assertEquals("com.example.second", state.expectedPackage())

        state.complete()
        assertNull(state.expectedPackage())

        assertTrue(state.start(1))
        assertTrue(state.bindExpectedPackage("com.example.third"))
        state.cancel()
        assertNull(state.expectedPackage())
    }

    @Test
    fun newTaskDoesNotInheritThePreviousForegroundPackage() {
        val state = TaskExecutionState()
        assertTrue(state.start(1))
        state.bindExpectedPackage("com.example.old")
        state.complete()

        assertTrue(state.start(1))
        assertNull(state.expectedPackage())
    }
}
