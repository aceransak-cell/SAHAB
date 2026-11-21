package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenResultMemoryTest {
    @Test
    fun resolvesOrdinalOnlyForSamePackageAndScreen() {
        ScreenResultMemory.update("com.example.app", "screen-a", listOf("First", "Second"))
        assertEquals("Second", ScreenResultMemory.resolve("com.example.app", "screen-a", 1))
        assertNull(ScreenResultMemory.resolve("com.example.app", "screen-b", 1))
    }

    @Test
    fun resolvesCandidateOnlyWhenThereIsOneUnambiguousMatch() {
        assertEquals(1, ScreenResultMemory.resolveCandidateIndex(
            listOf("Settings", "Open the technology channel", "Search"), "technology channel"
        ))
        assertNull(ScreenResultMemory.resolveCandidateIndex(
            listOf("Open channel", "Open channel details"), "Open channel"
        ))
        assertNull(ScreenResultMemory.resolveCandidateIndex(listOf("First", "Second"), "Missing"))
    }

    @Test
    fun ignoresBlankCandidatesWhenResolvingGroupedResultLabels() {
        assertEquals(1, ScreenResultMemory.resolveCandidateIndex(
            listOf("", "Technology channel", "Other"), "Technology channel"
        ))
        assertNull(ScreenResultMemory.resolveCandidateIndex(
            listOf("", "  ", "Other"), "Missing"
        ))
    }

    @Test
    fun resolvesGroupedResultLabelAgainstItsPrimaryClickableLabel() {
        assertEquals(0, ScreenResultMemory.resolveCandidateIndex(
            listOf("Title", "Settings"), "Title · Channel subtitle"
        ))
    }

    @Test
    fun refusesGroupedResultWhenMultipleCandidatesMatchDifferentSegments() {
        assertNull(ScreenResultMemory.resolveCandidateIndex(
            listOf("Title", "Channel subtitle"), "Title · Channel subtitle"
        ))
    }

    @Test
    fun resolvesLastVerifiedTargetOnlyOnSameScreen() {
        ScreenResultMemory.rememberTarget("com.example.app", "screen-a", "زر المتابعة")
        assertEquals("زر المتابعة", ScreenResultMemory.resolveReference("com.example.app", "screen-a"))
        assertNull(ScreenResultMemory.resolveReference("com.example.app", "screen-b"))
    }

    @Test
    fun doesNotReuseTargetAcrossApps() {
        ScreenResultMemory.rememberTarget("com.example.one", "screen-a", "Open")
        assertNull(ScreenResultMemory.resolveReference("com.example.two", "screen-a"))
    }

    @Test
    fun doesNotReuseResultsAcrossApps() {
        ScreenResultMemory.update("com.example.one", "screen-a", listOf("One"))
        assertNull(ScreenResultMemory.resolve("com.example.two", "screen-a", 0))
    }

    @Test
    fun refusesExpiredResultSnapshots() {
        ScreenResultMemory.clear()
        ScreenResultMemory.update("com.example.app", "screen-a", listOf("First"), 1_000L)
        assertEquals("First", ScreenResultMemory.resolve("com.example.app", "screen-a", 0, 31_000L))
        assertNull(ScreenResultMemory.resolve("com.example.app", "screen-a", 0, 31_001L))
        ScreenResultMemory.clear()
    }

    @Test
    fun refusesExpiredAndClockReversedTargets() {
        ScreenResultMemory.clear()
        ScreenResultMemory.rememberTarget("com.example.app", "screen-a", "زر المتابعة", 10_000L)
        assertEquals("زر المتابعة", ScreenResultMemory.resolveReference("com.example.app", "screen-a", 40_000L))
        assertNull(ScreenResultMemory.resolveReference("com.example.app", "screen-a", 40_001L))
        ScreenResultMemory.rememberTarget("com.example.app", "screen-a", "زر المتابعة", 10_000L)
        assertNull(ScreenResultMemory.resolveReference("com.example.app", "screen-a", 9_999L))
        ScreenResultMemory.clear()
    }
}
