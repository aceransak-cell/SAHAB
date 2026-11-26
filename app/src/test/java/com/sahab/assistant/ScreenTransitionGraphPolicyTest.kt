package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTransitionGraphPolicyTest {
    @Test
    fun ignoresBlankAndSelfTransitions() {
        assertTrue(ScreenTransitionGraphPolicy.record(emptyList(), "app", "a", "a").isEmpty())
        assertTrue(ScreenTransitionGraphPolicy.record(emptyList(), "", "a", "b").isEmpty())
    }

    @Test
    fun countsRepeatedObservedTransitions() {
        val once = ScreenTransitionGraphPolicy.record(emptyList(), "com.example", "hash-a", "hash-b")
        val twice = ScreenTransitionGraphPolicy.record(once, "com.example", "hash-a", "hash-b")
        assertEquals(1, twice.size)
        assertEquals(2, twice.single().observations)
    }

    @Test
    fun isolatesPackagesAndRanksFrequentDestinations() {
        val edges = listOf(
            ScreenTransitionGraphPolicy.Edge("app.one", "a", "b", 2),
            ScreenTransitionGraphPolicy.Edge("app.one", "a", "c", 7),
            ScreenTransitionGraphPolicy.Edge("app.two", "a", "d", 99)
        )
        val next = ScreenTransitionGraphPolicy.likelyNext(edges, "app.one", "a")
        assertEquals(listOf("c", "b"), next.map { it.toFingerprint })
    }

    @Test
    fun boundedGraphEvictsLeastObservedEdge() {
        val edges = listOf(
            ScreenTransitionGraphPolicy.Edge("app", "a", "b", 1),
            ScreenTransitionGraphPolicy.Edge("app", "a", "c", 8)
        )
        val updated = ScreenTransitionGraphPolicy.record(edges, "app", "a", "d", maxEdgesPerPackage = 2)
        assertEquals(2, updated.size)
        assertTrue(updated.none { it.toFingerprint == "b" })
        assertTrue(updated.any { it.toFingerprint == "d" })
    }
}
