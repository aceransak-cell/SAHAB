package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun rootlessWindowTransitionInvalidatesOutstandingTargets() {
        val tracker = InteractionGenerationTracker()
        val before = tracker.observeEvent("app", invalidatingEvent = false)
        val invalidated = tracker.observeEvent(null, invalidatingEvent = true)
        val afterReappearance = tracker.observeEvent("app", invalidatingEvent = false)

        assertEquals(before + 1L, invalidated)
        assertEquals(invalidated + 1L, afterReappearance)
    }

    @Test
    fun rootlessNonInvalidatingEventDoesNotDiscardCurrentGeneration() {
        val tracker = InteractionGenerationTracker()
        val before = tracker.observeEvent("app", invalidatingEvent = false)
        val unchanged = tracker.observeEvent(null, invalidatingEvent = false)

        assertEquals(before, unchanged)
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
    fun actualAccessibilityScrollEventsInvalidateButTextChangesDoNot() {
        assertTrue(AccessibilityGenerationEventPolicy.invalidatesTarget(0x00001000))
        assertTrue(AccessibilityGenerationEventPolicy.invalidatesTarget(0x00000020))
        assertTrue(AccessibilityGenerationEventPolicy.invalidatesTarget(0x00400000))
        assertTrue(AccessibilityGenerationEventPolicy.invalidatesTarget(0x00000008))
        assertFalse(AccessibilityGenerationEventPolicy.invalidatesTarget(0x00000010))
        assertFalse(AccessibilityGenerationEventPolicy.invalidatesTarget(0x00000800))
    }

    @Test
    fun scrollChangesInvalidateExistingTargetGeneration() {
        val tracker = InteractionGenerationTracker()
        val beforeScroll = tracker.observe("app", windowOrFocusChanged = false)
        val afterScroll = tracker.observe("app", windowOrFocusChanged = true)

        assertTrue(afterScroll > beforeScroll)
    }

}
