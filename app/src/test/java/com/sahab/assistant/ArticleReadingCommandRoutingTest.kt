package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArticleReadingCommandRoutingTest {

    @Test
    fun mapsArticleRequestsToDedicatedCommand() {
        assertEquals(
            SahabCommand.ReadAndSummarizeCurrentArticle,
            VoiceCommandParser.parse("لخص الموضوع")
        )
        assertEquals(
            SahabCommand.ReadAndSummarizeCurrentArticle,
            VoiceCommandParser.parse("افتح الموقع واقرأه")
        )
        assertEquals(
            SahabCommand.ReadAndSummarizeCurrentArticle,
            VoiceCommandParser.parse("summarize this article")
        )
    }

    @Test
    fun brainClassifiesArticleRequestsAsWebTasks() {
        val result = SahabBrain.interpret("لخص المقال")
        assertEquals(SahabIntentDomain.WEB_SEARCH, result.domain)
        assertEquals(SahabCommand.ReadAndSummarizeCurrentArticle, result.command)
        assertNull(result.taskPlan)
    }
}
