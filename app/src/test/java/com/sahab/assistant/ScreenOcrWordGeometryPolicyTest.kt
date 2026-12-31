package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenOcrWordGeometryPolicyTest {
    @Test
    fun onlyResultsFromTheExactSourceImageContributeWordCoordinates() {
        val matching = OcrResult(
            text = "Current",
            words = listOf(OcrWord("Current", OcrBounds(10, 10, 40, 25), 90f)),
            meanConfidence = 90,
            imageWidth = 100,
            imageHeight = 200
        )
        val mismatched = OcrResult(
            text = "Scaled",
            words = listOf(OcrWord("Scaled", OcrBounds(50, 50, 90, 70), 95f)),
            meanConfidence = 95,
            imageWidth = 50,
            imageHeight = 100
        )

        val words = ScreenOcrWordGeometryPolicy.validWords(
            listOf(matching, mismatched), 100, 200
        )

        assertEquals(listOf("Current"), words.map { it.text })
    }

    @Test
    fun invalidSourceDimensionsProduceNoWordGeometry() {
        val result = OcrResult(
            text = "Text",
            words = listOf(OcrWord("Text", OcrBounds(1, 1, 10, 10), 90f)),
            meanConfidence = 90,
            imageWidth = 100,
            imageHeight = 100
        )

        assertEquals(emptyList<OcrWord>(), ScreenOcrWordGeometryPolicy.validWords(listOf(result), 0, 100))
    }

    @Test
    fun malformedBoxesAndFailedResultsAreExcluded() {
        val valid = OcrResult(
            text = "Valid",
            words = listOf(OcrWord("Valid", OcrBounds(1, 1, 10, 10), 90f)),
            meanConfidence = 90,
            imageWidth = 100,
            imageHeight = 100
        )
        val failed = valid.copy(failureMessage = "backend failed")
        val malformed = valid.copy(
            words = listOf(
                OcrWord("Outside", OcrBounds(-1, 1, 10, 10), 90f),
                OcrWord("BadConfidence", OcrBounds(1, 1, 10, 10), Float.NaN)
            )
        )

        val words = ScreenOcrWordGeometryPolicy.validWords(
            listOf(valid, failed, malformed), 100, 100
        )

        assertEquals(listOf("Valid"), words.map { it.text })
    }
}
