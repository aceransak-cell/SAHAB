package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArticleExtractionPolicyTest {

    @Test
    fun prefersReadabilityWhenItRetainsMostOfTheSemanticCandidate() {
        val readability = "A".repeat(600)
        val fallback = "B".repeat(800)

        assertEquals(readability, ArticleExtractionPolicy.selectText(readability, fallback))
    }

    @Test
    fun fallsBackWhenReadabilityResultIsSubstantiallyShorter() {
        val readability = "A".repeat(300)
        val fallback = "B".repeat(900)

        assertEquals(fallback, ArticleExtractionPolicy.selectText(readability, fallback))
    }

    @Test
    fun trimsCandidatesAndRejectsShortExtractionResults() {
        assertEquals(
            "A".repeat(240),
            ArticleExtractionPolicy.selectText("  ${"A".repeat(240)}  ", "short")
        )
        assertNull(ArticleExtractionPolicy.selectText("too short", "also short"))
    }

    @Test
    fun usesFallbackWhenReadabilityCannotParseThePage() {
        val fallback = "B".repeat(500)

        assertEquals(fallback, ArticleExtractionPolicy.selectText(null, fallback))
    }
}
