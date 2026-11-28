package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiSearchClientTest {
    @Test
    fun parsesGroundedTextAndHttpsUrlCitations() {
        val response = """
            {
              "steps": [
                {
                  "type": "model_output",
                  "content": [
                    {
                      "type": "text",
                      "text": "هذا ملخص موثق.",
                      "annotations": [
                        {
                          "type": "url_citation",
                          "title": "مصدر موثوق",
                          "url": "https://example.com/article",
                          "start_index": 0,
                          "end_index": 18
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val answer = GeminiSearchClient.parseResponse(response)
        assertNotNull(answer)
        assertEquals("هذا ملخص موثق.", answer?.text)
        assertEquals(1, answer?.sources?.size)
        assertEquals("https://example.com/article", answer?.sources?.first()?.url)
    }

    @Test
    fun ignoresUnsafeCitationSchemes() {
        val response = """
            {
              "steps": [
                {
                  "type": "model_output",
                  "content": [
                    {
                      "type": "text",
                      "text": "نص",
                      "annotations": [
                        {"type": "url_citation", "url": "javascript:alert(1)", "title": "unsafe"},
                        {"type": "url_citation", "url": "http://example.com", "title": "not https"},
                        {"type": "url_citation", "url": "https://127.0.0.1/admin", "title": "private ip"},
                        {"type": "url_citation", "url": "https://router.local", "title": "local host"}
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val answer = GeminiSearchClient.parseResponse(response)
        assertNotNull(answer)
        assertTrue(answer?.sources.isNullOrEmpty())
    }


    @Test
    fun parsesSuccessfulUrlContextResultAsVerifiedArticleSource() {
        val response = """
            {
              "steps": [
                {
                  "type": "url_context_result",
                  "call_id": "url_call_1",
                  "result": [
                    {
                      "url": "https://example.com/article",
                      "status": "success",
                      "title": "Example article"
                    }
                  ]
                },
                {
                  "type": "model_output",
                  "content": [
                    {"type": "text", "text": "ملخص المقالة."}
                  ]
                }
              ]
            }
        """.trimIndent()

        val answer = GeminiSearchClient.parseResponse(response)
        assertNotNull(answer)
        assertEquals("ملخص المقالة.", answer?.text)
        assertEquals("https://example.com/article", answer?.sources?.single()?.url)
        assertEquals("success", answer?.urlContextResults?.single()?.status)
    }

    @Test
    fun ignoresFailedUrlContextResults() {
        val response = """
            {
              "steps": [
                {
                  "type": "url_context_result",
                  "call_id": "url_call_1",
                  "is_error": true,
                  "result": [
                    {"url": "https://example.com/article", "status": "paywall"}
                  ]
                },
                {
                  "type": "model_output",
                  "content": [
                    {"type": "text", "text": "لا يمكن الوصول إلى المقالة."}
                  ]
                }
              ]
            }
        """.trimIndent()

        val answer = GeminiSearchClient.parseResponse(response)
        assertNotNull(answer)
        assertTrue(answer?.sources.isNullOrEmpty())
        assertEquals("paywall", answer?.urlContextResults?.single()?.status)
    }

    @Test
    fun malformedResponseDoesNotBecomeAnAnswer() {
        assertNull(GeminiSearchClient.parseResponse("{not-json"))
        assertNull(GeminiSearchClient.parseResponse("""{"id":"response-without-steps"}"""))
        assertNull(GeminiSearchClient.parseResponse("""{"steps":"wrong-shape"}"""))
    }


    @Test
    fun responseWithoutUsableModelTextIsRejected() {
        assertNull(GeminiSearchClient.parseResponse("""{"steps":[]}"""))
        assertNull(GeminiSearchClient.parseResponse(
            """{"steps":[{"type":"url_context_result","result":[]}]}"""
        ))
        assertNull(GeminiSearchClient.parseResponse(
            """{"steps":[{"type":"model_output","content":"not-an-array"}]}"""
        ))
        assertNull(GeminiSearchClient.parseResponse(
            """{"steps":[{"type":"model_output","content":[{"type":"text","text":"  "}]}]}"""
        ))
    }

    @Test
    fun ignoresMalformedStepsWhenAValidModelTextStepExists() {
        val response = """
            {
              "steps": [
                null,
                {"type": "model_output", "content": "invalid"},
                {
                  "type": "model_output",
                  "content": [{"type": "text", "text": "نتيجة صالحة"}]
                }
              ]
            }
        """.trimIndent()

        assertEquals("نتيجة صالحة", GeminiSearchClient.parseResponse(response)?.text)
    }

    @Test
    fun onlyPublicHttpsArticleUrlsAreAccepted() {
        assertTrue(GeminiSearchClient.isSafeHttpsUrl("https://example.com/article"))
        assertFalse(GeminiSearchClient.isSafeHttpsUrl("http://example.com/article"))
        assertFalse(GeminiSearchClient.isSafeHttpsUrl("https://localhost/admin"))
        assertFalse(GeminiSearchClient.isSafeHttpsUrl("https://router.local"))
        assertFalse(GeminiSearchClient.isSafeHttpsUrl("https://127.0.0.1/admin"))
        assertFalse(GeminiSearchClient.isSafeHttpsUrl("https://192.168.1.1/admin"))
        assertFalse(GeminiSearchClient.isSafeHttpsUrl("https://10.0.0.5/admin"))
        assertFalse(GeminiSearchClient.isSafeHttpsUrl("https://127.1/admin"))
        assertFalse(GeminiSearchClient.isSafeHttpsUrl("https://0177.0.0.1/admin"))
        assertFalse(GeminiSearchClient.isSafeHttpsUrl("https://0x7f.0.0.1/admin"))
        assertFalse(GeminiSearchClient.isSafeHttpsUrl("https://192.0.2.10/admin"))
        assertFalse(GeminiSearchClient.isSafeHttpsUrl("https://198.18.0.1/admin"))
        assertFalse(GeminiSearchClient.isSafeHttpsUrl("https://203.0.113.5/admin"))
        assertFalse(GeminiSearchClient.isSafeHttpsUrl("https://bad..example.com/article"))
    }

    @Test
    fun articleFallbackNeverBypassesPaywallUnsafeOrFetchError() {
        val extractedChars = 2_000
        assertFalse(GeminiSearchClient.shouldUseExtractedArticleFallback(
            retrievalStatus = "paywall",
            providerFailure = null,
            allowFallback = true,
            extractedChars = extractedChars
        ))
        assertFalse(GeminiSearchClient.shouldUseExtractedArticleFallback(
            retrievalStatus = "unsafe",
            providerFailure = null,
            allowFallback = true,
            extractedChars = extractedChars
        ))
        assertFalse(GeminiSearchClient.shouldUseExtractedArticleFallback(
            retrievalStatus = "error",
            providerFailure = null,
            allowFallback = true,
            extractedChars = extractedChars
        ))
    }

    @Test
    fun articleFallbackIsDisabledForProviderOutageOrIncompleteExtraction() {
        assertFalse(GeminiSearchClient.shouldUseExtractedArticleFallback(
            retrievalStatus = null,
            providerFailure = "خدمة Google Gemini مشغولة أو لم تستجب في الوقت المحدد.",
            allowFallback = true,
            extractedChars = 2_000
        ))
        assertFalse(GeminiSearchClient.shouldUseExtractedArticleFallback(
            retrievalStatus = null,
            providerFailure = null,
            allowFallback = true,
            extractedChars = 499
        ))
        assertFalse(GeminiSearchClient.shouldUseExtractedArticleFallback(
            retrievalStatus = null,
            providerFailure = null,
            allowFallback = false,
            extractedChars = 2_000
        ))
        assertTrue(GeminiSearchClient.shouldUseExtractedArticleFallback(
            retrievalStatus = null,
            providerFailure = null,
            allowFallback = true,
            extractedChars = 500
        ))
    }

    @Test
    fun articleSourceMustMatchTheExactRequestedHost() {
        assertTrue(GeminiSearchClient.sameHost(
            "https://news.example.com/article",
            "https://news.example.com/other"
        ))
        assertFalse(GeminiSearchClient.sameHost(
            "https://attacker.example.com/article",
            "https://example.com/article"
        ))
        assertFalse(GeminiSearchClient.sameHost(
            "https://example.com.evil.test/article",
            "https://example.com/article"
        ))
    }

    @Test
    fun chunkingPreservesLongParagraphCharactersWithoutTruncation() {
        val source = "abcdefghijklmnopqrstuvwxyz"
        val chunks = GeminiSearchClient.splitIntoChunks(source, maxChars = 7)

        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 7 })
        assertEquals(source, chunks.joinToString(""))
    }

    @Test
    fun chunkingPreservesParagraphBoundariesAndAllText() {
        val source = "First paragraph.\n\nSecond paragraph.\n\nThird paragraph."
        val chunks = GeminiSearchClient.splitIntoChunks(source, maxChars = 22)

        assertTrue(chunks.size > 1)
        assertFalse(chunks.any { it.isBlank() })
        assertEquals(source, chunks.joinToString("\n\n"))
    }
}
