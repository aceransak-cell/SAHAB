package com.sahab.assistant

import org.junit.Assert.*
import org.junit.Test

class ResearchEvidenceLedgerTest {
    @Test fun rssEntriesBecomeDeduplicatedHttpsEvidence() {
        val feed = RssResearchAgent.Feed("Feed", "https://news.example/feed", listOf(
            RssResearchAgent.Entry("Story A", "https://news.example/a", "Verified excerpt A", "2026-12-30"),
            RssResearchAgent.Entry("Story A duplicate", "https://news.example/a", "Duplicate", null),
            RssResearchAgent.Entry("Unsafe", "http://news.example/b", "Not accepted", null)
        ))
        val brief = ResearchEvidenceLedger.fromRss("Research topic", feed, 100L)
        assertEquals(1, brief.sources.size)
        assertTrue(ResearchEvidenceLedger.validate(brief))
        assertEquals("Verified excerpt A", brief.sources.single().excerpt)
    }

    @Test fun invalidBriefCannotProduceScript() {
        val brief = ResearchEvidenceLedger.Brief("Topic", 100L, emptyList())
        assertNull(SourceGroundedScriptAgent.draft(brief))
    }

    @Test fun scriptScenesRetainSourceIdsAndUrls() {
        val feed = RssResearchAgent.Feed("Feed", "https://news.example/feed", listOf(
            RssResearchAgent.Entry("Story A", "https://news.example/a", "A source-backed statement.", null),
            RssResearchAgent.Entry("Story B", "https://news.example/b", "Another source-backed statement.", null)
        ))
        val brief = ResearchEvidenceLedger.fromRss("Topic", feed, 100L)
        val draft = SourceGroundedScriptAgent.draft(brief)
        assertNotNull(draft)
        assertEquals(2, draft!!.scenes.size)
        assertEquals(brief.sources.first().id, draft.scenes.first().sourceIds.single())
        assertEquals(brief.sources.first().uri, draft.scenes.first().sourceUrls.single())
        assertTrue(SourceGroundedScriptAgent.render(draft).contains("https://news.example/a"))
    }
}
