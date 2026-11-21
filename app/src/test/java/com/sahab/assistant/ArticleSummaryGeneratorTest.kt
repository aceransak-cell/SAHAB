package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleSummaryGeneratorTest {

    @Test
    fun selectsOrderedSourceSentencesAndProducesConclusion() {
        val article = """
            Artificial intelligence is changing how people use computers. Researchers are building systems
            that can understand language, images, and complex instructions. These systems can help people
            search large collections of information and discover useful patterns.

            Safety is an important part of artificial intelligence development. Developers evaluate systems
            to reduce errors and prevent harmful outcomes. Reliable tools should explain uncertainty and
            avoid claiming success when an action has not been verified.

            Education is another area affected by these technologies. Students can use digital tools to
            explore difficult subjects and receive explanations at different levels. Teachers remain
            important because they provide context, judgment, and personal guidance.
        """.trimIndent()
        val result = ArticleSummaryGenerator.summarize("Artificial intelligence and education", article)
        assertNotNull(result)
        assertEquals(5, result!!.points.size)
        assertTrue(result.points.first().contains("Artificial intelligence"))
        assertTrue(result.conclusion.isNotBlank())
        assertTrue(result.wordCount >= 80)
    }

    @Test
    fun refusesShortOrInsufficientArticleText() {
        assertEquals(null, ArticleSummaryGenerator.summarize("Short", "This is a short page."))
    }
}
