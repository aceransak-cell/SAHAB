package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrGeometryTest {
    @Test fun validatesBoundingBoxes() {
        assertTrue(OcrBounds(1, 2, 20, 30).isValid)
        assertFalse(OcrBounds(10, 10, 10, 30).isValid)
        assertFalse(OcrBounds(10, 20, 30, 10).isValid)
    }

    @Test fun identifiesUsableOcrWords() {
        assertTrue(OcrWord("مرحبا", OcrBounds(0, 0, 30, 15), 92f).hasUsableGeometry)
        assertFalse(OcrWord(" ", OcrBounds(0, 0, 30, 15), 92f).hasUsableGeometry)
        assertFalse(OcrWord("نص", OcrBounds(0, 0, 0, 15), 92f).hasUsableGeometry)
    }

    @Test fun groupsWordsIntoLinesWithoutReorderingArabicWords() {
        val words = listOf(
            OcrWord("مرحبا", OcrBounds(80, 10, 120, 30), 90f),
            OcrWord("بك", OcrBounds(40, 12, 70, 31), 80f),
            OcrWord("السطر", OcrBounds(10, 70, 65, 90), 95f)
        )
        val lines = OcrLineGrouper.group(words)
        assertEquals(2, lines.size)
        assertEquals("مرحبا بك", lines[0].text)
        assertEquals("السطر", lines[1].text)
        assertEquals(85f, lines[0].confidence, 0.01f)
    }

    @Test fun ocrCacheExpiresAndIsScreenScoped() {
        val result = OcrResult("مرحبا", listOf(OcrWord("مرحبا", OcrBounds(1, 2, 20, 30), 90f)), 90)
        ScreenOcrMemory.record("app.one", "screen-a", result, 1000L)
        assertEquals(result, ScreenOcrMemory.current("app.one", "screen-a", 2000L))
        assertEquals(null, ScreenOcrMemory.current("app.two", "screen-a", 2000L))
        ScreenOcrMemory.record("app.one", "screen-a", result, 1000L)
        assertEquals(null, ScreenOcrMemory.current("app.one", "screen-a", 31_001L))
    }
}
