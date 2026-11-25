package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InteractionGenerationTrackerTest {

    @Test
    fun packageChangesInvalidateExistingTargetGeneration() {
        val tracker = InteractionGenerationTracker()
        val first = tracker.observe("app.one", windowOrFocusChanged = false)
        val samePackage = tracker.observe("app.one", windowOrFocusChanged = false)
        val changedPackage = tracker.observe("app.two", windowOrFocusChanged = false)

        assertEquals(first, samePackage)
        assertTrue(changedPackage > samePackage)
    }

    @Test
    fun windowOrFocusChangesAdvanceGenerationWithinSamePackage() {
        val tracker = InteractionGenerationTracker()
        val first = tracker.observe("app", windowOrFocusChanged = false)
        val changed = tracker.observe("app", windowOrFocusChanged = true)

        assertTrue(changed > first)
    }

    @Test
    fun serviceInvalidationAdvancesGenerationAndClearsPackageObservation() {
        val tracker = InteractionGenerationTracker()
        val first = tracker.observe("app", windowOrFocusChanged = false)
        val invalidated = tracker.invalidate()
        val reconnected = tracker.observe("app", windowOrFocusChanged = false)

        assertTrue(invalidated > first)
        assertTrue(reconnected > invalidated)
    }
    @Test
    fun scrollChangesInvalidateExistingTargetGeneration() {
        val tracker = InteractionGenerationTracker()
        val beforeScroll = tracker.observe("app", windowOrFocusChanged = false)
        val afterScroll = tracker.observe("app", windowOrFocusChanged = true)

        assertTrue(afterScroll > beforeScroll)
    }

}
