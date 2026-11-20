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

    @Test fun ocrCacheExpiresAndIsScreenScoped() {
        val result = OcrResult("مرحبا", listOf(OcrWord("مرحبا", OcrBounds(1, 2, 20, 30), 90f)), 90)
        ScreenOcrMemory.record("app.one", "screen-a", result, 1000L)
        assertEquals(result, ScreenOcrMemory.current("app.one", "screen-a", 2000L))
        assertEquals(null, ScreenOcrMemory.current("app.two", "screen-a", 2000L))
        ScreenOcrMemory.record("app.one", "screen-a", result, 1000L)
        assertEquals(null, ScreenOcrMemory.current("app.one", "screen-a", 31_001L))
    }
}
