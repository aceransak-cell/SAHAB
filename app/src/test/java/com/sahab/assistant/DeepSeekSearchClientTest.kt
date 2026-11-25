package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepSeekSearchClientTest {
    @Test
    fun parsesStructuredSearchResultsAndPreservesCitationMetadata() {
        val raw = """
            {
              "results": [
                {
                  "title": "Official research",
                  "url": "https://example.com/report",
                  "summary": "A structured summary.",
                  "snippet": "Short snippet.",
                  "date": "2026-11-20T00:00:00Z",
                  "authority": 4
                }
              ]
            }
        """.trimIndent()

        val results = DeepSeekSearchClient.verifiedSearchResults(raw)
        assertEquals(1, results.size)
        assertEquals("Official research", results.single().title)
        assertEquals("https://example.com/report", results.single().url)
        assertEquals("2026-11-20T00:00:00Z", results.single().date)
        assertEquals(4, results.single().authority)
    }

    @Test
    fun rejectsUnsafeOrMalformedSearchCitations() {
        val raw = """
            {
              "results": [
                {"title":"Public","url":"https://example.com/a","summary":"valid"},
                {"title":"Plain HTTP","url":"http://example.com/a","summary":"not secure"},
                {"title":"Private IP","url":"https://192.168.1.10/a","summary":"private"},
                {"title":"Missing summary","url":"https://example.org/a"}
              ]
            }
        """.trimIndent()

        val results = DeepSeekSearchClient.verifiedSearchResults(raw)
        assertEquals(1, results.size)
        assertEquals("Public", results.single().title)
    }

    @Test
    fun dropsNullSearchFieldsAndOutOfRangeCitationMarkers() {
        val raw = """
            {
              "results": [
                {"title":"No summary","url":"https://example.org/a","summary":null,"snippet":null},
                {"title":"Valid","url":"https://example.com/a","summary":"Evidence"}
              ]
            }
        """.trimIndent()
        assertEquals(1, DeepSeekSearchClient.verifiedSearchResults(raw).size)
        assertEquals(
            "Claim [1] and another claim .",
            DeepSeekSearchClient.sanitizeCitationMarkers("Claim [1] and another claim [3].", 1)
        )
    }

    @Test
    fun parsesChatCompletionTextAndRejectsMalformedResponses() {
        val raw = """
            {
              "choices": [
                {"message": {"role":"assistant","content":"ملخص موثق [1]."}}
              ]
            }
        """.trimIndent()

        assertEquals("ملخص موثق [1].", DeepSeekSearchClient.parseCompletionText(raw))
        assertTrue(DeepSeekSearchClient.parseCompletionText("{bad json").isBlank())
    }
}
