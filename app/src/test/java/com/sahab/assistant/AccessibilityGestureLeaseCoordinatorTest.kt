package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityGestureLeaseCoordinatorTest {
    @Test
    fun onlyOneSahabGestureCanOwnTheDispatchGate() {
        val coordinator = AccessibilityGestureLeaseCoordinator()
        val first = coordinator.acquire()
        assertNotNull(first)
        assertNull(coordinator.acquire())
        assertTrue(coordinator.release(first!!))
        assertNotNull(coordinator.acquire())
    }

    @Test
    fun scrollRequiresEveryRequestedStepAndObservedMovement() {
        assertFalse(ScrollCompletionPolicy.isFullyVerified(2, 0, false))
        assertFalse(ScrollCompletionPolicy.isFullyVerified(2, 1, true))
        assertFalse(ScrollCompletionPolicy.isFullyVerified(2, 2, false))
        assertTrue(ScrollCompletionPolicy.isFullyVerified(2, 2, true))
    }

    @Test
    fun staleCompletionCannotReleaseANewerGesture() {
        val coordinator = AccessibilityGestureLeaseCoordinator()
        val first = coordinator.acquire()!!
        assertTrue(coordinator.release(first))
        val second = coordinator.acquire()!!
        assertFalse(coordinator.release(first))
        assertTrue(coordinator.currentLease() == second)
        assertTrue(coordinator.release(second))
    }
}
