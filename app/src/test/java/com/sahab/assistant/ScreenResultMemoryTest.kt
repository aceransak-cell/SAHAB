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
}
