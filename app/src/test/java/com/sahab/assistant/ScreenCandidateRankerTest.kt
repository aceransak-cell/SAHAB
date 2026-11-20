package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenCandidateRankerTest {
    @Test
    fun excludesInvisibleDisabledAndTinyControls() {
        val items = listOf(
            ScreenCandidateRanker.Candidate("Result one", 100, 0, 300, 80, "TextView"),
            ScreenCandidateRanker.Candidate("Hidden result", 200, 0, 300, 80, "TextView", visible = false),
            ScreenCandidateRanker.Candidate("Disabled result", 300, 0, 300, 80, "Button", enabled = false),
            ScreenCandidateRanker.Candidate("Icon", 400, 0, 24, 24, "ImageButton")
        )
        assertEquals(listOf(0), ScreenCandidateRanker.orderedIndices(items, 80, 32))
    }

    @Test
    fun keepsVisualReadingOrderForResultCandidates() {
        val items = listOf(
            ScreenCandidateRanker.Candidate("Second result", 220, 0, 320, 90, "TextView"),
            ScreenCandidateRanker.Candidate("First result", 100, 0, 320, 90, "TextView"),
            ScreenCandidateRanker.Candidate("Right side", 100, 400, 120, 90, "Button")
        )
        assertEquals(listOf(1, 2, 0), ScreenCandidateRanker.orderedIndices(items, 80, 32))
    }
}
