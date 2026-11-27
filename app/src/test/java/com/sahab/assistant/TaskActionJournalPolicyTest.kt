package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskActionJournalPolicyTest {
    @Test
    fun preparedCanOnlyBecomeDispatchedOrFailed() {
        assertTrue(TaskActionJournal.canTransition(
            TaskActionJournal.State.PREPARED,
            TaskActionJournal.State.DISPATCHED
        ))
        assertTrue(TaskActionJournal.canTransition(
            TaskActionJournal.State.PREPARED,
            TaskActionJournal.State.FAILED
        ))
        assertFalse(TaskActionJournal.canTransition(
            TaskActionJournal.State.PREPARED,
            TaskActionJournal.State.VERIFIED
        ))
    }

    @Test
    fun dispatchedCanBecomeVerifiedFailedOrUnknown() {
        val terminal = listOf(
            TaskActionJournal.State.VERIFIED,
            TaskActionJournal.State.FAILED,
            TaskActionJournal.State.UNKNOWN
        )
        terminal.forEach { target ->
            assertTrue(TaskActionJournal.canTransition(
                TaskActionJournal.State.DISPATCHED,
                target
            ))
        }
    }

    @Test
    fun terminalStatesCannotBeRewritten() {
        listOf(
            TaskActionJournal.State.VERIFIED,
            TaskActionJournal.State.FAILED,
            TaskActionJournal.State.UNKNOWN
        ).forEach { state ->
            assertFalse(TaskActionJournal.canTransition(state, TaskActionJournal.State.DISPATCHED))
            assertFalse(TaskActionJournal.canTransition(state, TaskActionJournal.State.VERIFIED))
        }
    }

    @Test
    fun processDeathRecoveryNeverTreatsDispatchedAsSuccessOrRetryable() {
        assertEquals(
            TaskActionJournal.State.FAILED,
            TaskActionJournal.recoverState(TaskActionJournal.State.PREPARED)
        )
        assertEquals(
            TaskActionJournal.State.UNKNOWN,
            TaskActionJournal.recoverState(TaskActionJournal.State.DISPATCHED)
        )
        assertEquals(
            TaskActionJournal.State.VERIFIED,
            TaskActionJournal.recoverState(TaskActionJournal.State.VERIFIED)
        )
    }
}
