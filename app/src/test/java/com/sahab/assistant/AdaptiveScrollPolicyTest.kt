package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveScrollPolicyTest {
    @Test
    fun boundsScrollRequestsAndPreservesSmallFractions() {
        assertEquals(10, AdaptiveScrollPolicy.plan(99, 0.25f).maxSteps)
        assertEquals(1, AdaptiveScrollPolicy.plan(0, 0.25f).maxSteps)
        assertEquals(0.25f, AdaptiveScrollPolicy.plan(1, 0.25f).fraction)
        assertEquals(0.85f, AdaptiveScrollPolicy.plan(1, 1.5f).fraction)
    }

    @Test
    fun continuesOnlyWhenTheScreenActuallyMoves() {
        val monitor = ScrollProgressMonitor(AdaptiveScrollPolicy.plan(4, 0.25f))
        assertTrue(monitor.observe(true, "screen-1", "screen-2"))
        assertFalse(monitor.observe(true, "screen-2", "screen-2"))
        assertEquals(true to true, monitor.result())
    }

    @Test
    fun stopsImmediatelyWhenTheFirstGestureMakesNoProgress() {
        val monitor = ScrollProgressMonitor(AdaptiveScrollPolicy.plan(5, 0.65f))
        assertFalse(monitor.observe(true, "same", "same"))
        assertEquals(true to false, monitor.result())
    }

    @Test
    fun rejectsUnacceptedOrUnobservableMovement() {
        val monitor = ScrollProgressMonitor(AdaptiveScrollPolicy.plan(3, 0.5f))
        assertFalse(monitor.observe(false, "before", "after"))
        assertEquals(false to false, monitor.result())
    }
}


class AccessibilityScrollCompletionPolicyTest {
    @Test
    fun fullScrollRequiresAllRequestedStepsAndAtLeastOneObservedMovement() {
        assertTrue(ScrollCompletionPolicy.isFullyVerified(1, 1, true))
        assertTrue(ScrollCompletionPolicy.isFullyVerified(4, 4, true))
        assertFalse(ScrollCompletionPolicy.isFullyVerified(4, 3, true))
        assertFalse(ScrollCompletionPolicy.isFullyVerified(4, 4, false))
        assertFalse(ScrollCompletionPolicy.isFullyVerified(0, 0, true))
    }
}
