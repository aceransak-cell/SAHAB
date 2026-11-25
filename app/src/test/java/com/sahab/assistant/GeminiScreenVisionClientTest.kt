package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiScreenVisionClientTest {

    @Test
    fun parsesStructuredArabicControlAndNormalizedBounds() {
        val raw = """
            {
              "summary": "شاشة محادثة",
              "controls": [
                {
                  "purpose": "إرسال",
                  "bounds": {"left": 0.8, "top": 0.7, "right": 0.95, "bottom": 0.82},
                  "confidence": 0.94,
                  "evidence": "سهم ورقي بمحاذاة حقل الرسالة"
                }
              ]
            }
        """.trimIndent()

        val parsed = GeminiScreenVisionClient.parseStructuredAnswer(raw)

        assertEquals("شاشة محادثة", parsed.first)
        assertEquals(1, parsed.second.size)
        assertEquals("إرسال", parsed.second.single().purpose)
        assertTrue(parsed.second.single().bounds.isValid)
        assertEquals(0.94f, parsed.second.single().confidence, 0.001f)
    }

    @Test
    fun rejectsOutOfRangeBoundsAndInvalidConfidence() {
        val raw = """
            {
              "summary": "واجهة",
              "controls": [
                {
                  "purpose": "زر وهمي",
                  "bounds": {"left": -0.2, "top": 0.1, "right": 0.3, "bottom": 0.4},
                  "confidence": 0.99
                },
                {
                  "purpose": "زر آخر",
                  "bounds": {"left": 0.1, "top": 0.1, "right": 0.3, "bottom": 0.4},
                  "confidence": 1.4
                }
              ]
            }
        """.trimIndent()

        val parsed = GeminiScreenVisionClient.parseStructuredAnswer(raw)

        assertTrue(parsed.second.isEmpty())
    }

    @Test
    fun malformedModelJsonFallsBackToTextWithoutInventingControls() {
        val raw = "لا أستطيع تحديد وظيفة الأيقونة بثقة."

        val parsed = GeminiScreenVisionClient.parseStructuredAnswer(raw)

        assertEquals(raw, parsed.first)
        assertTrue(parsed.second.isEmpty())
    }
}
