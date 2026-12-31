package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrReadingOrderPolicyTest {
    private fun word(text: String, left: Int, top: Int, right: Int, bottom: Int, confidence: Float = 90f) =
        OcrWord(text, OcrBounds(left, top, right, bottom), confidence)

    @Test
    fun sortsArabicWordsRightToLeftRegardlessOfBackendOrder() {
        val lines = OcrReadingOrderPolicy.group(
            listOf(
                word("العالم", 10, 10, 55, 30),
                word("مرحبا", 70, 11, 120, 31)
            )
        )

        assertEquals(1, lines.size)
        assertEquals("مرحبا العالم", lines.single().text)
    }

    @Test
    fun sortsLatinWordsLeftToRightRegardlessOfBackendOrder() {
        val lines = OcrReadingOrderPolicy.group(
            listOf(
                word("world", 70, 10, 120, 30),
                word("Hello", 10, 11, 55, 31)
            )
        )

        assertEquals("Hello world", lines.single().text)
    }

    @Test
    fun ordersRowsFromTopToBottomWhenInputIsShuffled() {
        val lines = OcrReadingOrderPolicy.group(
            listOf(
                word("third", 10, 70, 50, 88),
                word("first", 10, 10, 45, 28),
                word("second", 10, 40, 60, 58)
            )
        )

        assertEquals(listOf("first", "second", "third"), lines.map { it.text })
    }

    @Test
    fun removesNearIdenticalOverlappingDuplicatesAndKeepsHigherConfidence() {
        val lines = OcrReadingOrderPolicy.group(
            listOf(
                word("Continue", 10, 10, 70, 30, 72f),
                word("continue", 11, 10, 71, 30, 96f)
            )
        )

        assertEquals(1, lines.size)
        assertEquals("continue", lines.single().text)
        assertEquals(96f, lines.single().confidence, 0.01f)
    }

    @Test
    fun preservesRepeatedWordsWhenTheirBoxesDoNotOverlap() {
        val lines = OcrReadingOrderPolicy.group(
            listOf(
                word("OK", 10, 10, 35, 30),
                word("OK", 70, 10, 95, 30)
            )
        )

        assertEquals("OK OK", lines.single().text)
    }

    @Test
    fun doesNotMergeDistantColumnsIntoOneOcrLine() {
        val lines = OcrReadingOrderPolicy.group(
            listOf(
                word("Wi-Fi", 10, 10, 55, 30),
                word("Connected", 210, 10, 290, 30)
            )
        )

        assertEquals(2, lines.size)
        assertEquals(setOf("Wi-Fi", "Connected"), lines.map { it.text }.toSet())
    }

    @Test
    fun doesNotLetTallWordBridgeTwoSeparateRows() {
        val lines = OcrReadingOrderPolicy.group(
            listOf(
                word("top", 10, 10, 40, 28),
                word("bottom", 10, 34, 55, 52),
                word("tall", 70, 10, 100, 52)
            )
        )

        assertEquals(3, lines.size)
        assertTrue(lines.any { it.text == "tall" })
        assertTrue(lines.any { it.text == "top" })
        assertTrue(lines.any { it.text == "bottom" })
    }

    @Test
    fun rejectsNonFiniteAndOutOfRangeConfidence() {
        val lines = OcrReadingOrderPolicy.group(
            listOf(
                word("valid", 10, 10, 50, 30, 90f),
                word("nan", 60, 10, 90, 30, Float.NaN),
                word("infinite", 100, 10, 150, 30, Float.POSITIVE_INFINITY),
                word("negative", 160, 10, 200, 30, -1f),
                word("too-high", 210, 10, 250, 30, 101f)
            )
        )

        assertEquals(listOf("valid"), lines.map { it.text })
    }

    @Test
    fun capsInputBeforeGroupingAndIsDeterministic() {
        val words = (0 until 2_100).map { index ->
            word("w$index", index * 2, 10, index * 2 + 1, 20)
        }
        val first = OcrReadingOrderPolicy.group(words)
        val second = OcrReadingOrderPolicy.group(words.reversed())

        assertTrue(first.size <= OcrResult.MAX_WORDS)
        assertEquals(first, second)
    }
}
