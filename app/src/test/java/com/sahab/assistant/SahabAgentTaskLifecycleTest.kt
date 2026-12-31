package com.sahab.assistant

import org.junit.Assert.*
import org.junit.Test

class SahabAgentTaskLifecycleTest {
    @Test fun createdTaskCanEnterQueueButCannotJumpToRunning() {
        assertTrue(SahabAgentTaskLifecycle.canTransition(SahabAgentTaskState.CREATED, SahabAgentTaskState.QUEUED))
        assertFalse(SahabAgentTaskLifecycle.canTransition(SahabAgentTaskState.CREATED, SahabAgentTaskState.RUNNING))
    }

    @Test fun queuedTasksCanBeClaimedAndApprovedTasksCanWait() {
        assertTrue(SahabAgentTaskLifecycle.canTransition(SahabAgentTaskState.QUEUED, SahabAgentTaskState.RUNNING))
        assertTrue(SahabAgentTaskLifecycle.canTransition(SahabAgentTaskState.QUEUED, SahabAgentTaskState.WAITING_FOR_APPROVAL))
        assertTrue(SahabAgentTaskLifecycle.canTransition(SahabAgentTaskState.RUNNING, SahabAgentTaskState.CANCELLED))
        assertTrue(SahabAgentTaskLifecycle.canTransition(SahabAgentTaskState.RUNNING, SahabAgentTaskState.EXPIRED))
    }

    @Test fun approvalAndUserInputPathsAreExplicit() {
        assertTrue(SahabAgentTaskLifecycle.canTransition(SahabAgentTaskState.PLANNED, SahabAgentTaskState.WAITING_FOR_APPROVAL))
        assertTrue(SahabAgentTaskLifecycle.canTransition(SahabAgentTaskState.RUNNING, SahabAgentTaskState.NEEDS_USER_INPUT))
        assertTrue(SahabAgentTaskLifecycle.canTransition(SahabAgentTaskState.NEEDS_USER_INPUT, SahabAgentTaskState.QUEUED))
    }

    @Test fun terminalStatesCannotRestart() {
        SahabAgentTaskState.values().filter(SahabAgentTaskLifecycle::isTerminal).forEach { terminal ->
            assertTrue(SahabAgentTaskLifecycle.allowedNextStates(terminal).isEmpty())
            assertFalse(SahabAgentTaskLifecycle.canTransition(terminal, SahabAgentTaskState.RUNNING))
        }
    }

    @Test fun runningTaskCanFinishOrStopButNotReturnDirectlyToCreated() {
        assertTrue(SahabAgentTaskLifecycle.canTransition(SahabAgentTaskState.RUNNING, SahabAgentTaskState.SUCCEEDED))
        assertTrue(SahabAgentTaskLifecycle.canTransition(SahabAgentTaskState.RUNNING, SahabAgentTaskState.FAILED))
        assertFalse(SahabAgentTaskLifecycle.canTransition(SahabAgentTaskState.RUNNING, SahabAgentTaskState.CREATED))
    }
}
