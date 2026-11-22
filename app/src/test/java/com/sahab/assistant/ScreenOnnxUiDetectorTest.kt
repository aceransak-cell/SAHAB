package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenOnnxUiDetectorTest {

    @Test
    fun decodesChannelFirstSingleClassYoloOutput() {
        val values = floatArrayOf(
            320f, 100f, 200f,
            320f, 100f, 100f,
            120f, 40f, 0f,
            80f, 40f, 40f,
            0.95f, 0.88f, 0.99f
        )

        val result = ScreenOnnxOutputDecoder.decodeNav001(
            values = values,
            shape = longArrayOf(1, 5, 3)
        )

        assertEquals(2, result.size)
        assertEquals(0, result[0].classIndex)
        assertEquals(260, result[0].bounds.left)
        assertEquals(280, result[0].bounds.top)
        assertEquals(380, result[0].bounds.right)
        assertEquals(360, result[0].bounds.bottom)
        assertEquals(0.95f, result[0].confidence, 0.0001f)
    }

    @Test
    fun decodesCandidateFirstSingleClassYoloOutput() {
        val values = floatArrayOf(
            320f, 320f, 120f, 80f, 0.95f,
            100f, 100f, 40f, 40f, 0.88f
        )

        val result = ScreenOnnxOutputDecoder.decodeNav001(
            values = values,
            shape = longArrayOf(1, 2, 5)
        )

        assertEquals(2, result.size)
        assertEquals(0, result[0].classIndex)
        assertEquals(80, result[1].bounds.left)
        assertEquals(80, result[1].bounds.top)
    }

    @Test
    fun rejectsInvalidShapeAndMalformedTensorLength() {
        assertTrue(
            ScreenOnnxOutputDecoder.decodeNav001(
                values = FloatArray(10),
                shape = longArrayOf(1, 4, 2)
            ).isEmpty()
        )
        assertTrue(
            ScreenOnnxOutputDecoder.decodeNav001(
                values = FloatArray(9),
                shape = longArrayOf(1, 5, 2)
            ).isEmpty()
        )
    }

    @Test
    fun rejectsNonFiniteLowScoreAndInvalidGeometry() {
        val values = floatArrayOf(
            Float.NaN, Float.NaN, 100f, 100f,
            320f, 100f, 100f, 100f,
            120f, 40f, 0f, 40f,
            80f, 40f, 40f, 0f,
            0.95f, 0.9f, 0.99f, 0.1f
        )

        val result = ScreenOnnxOutputDecoder.decodeNav001(
            values = values,
            shape = longArrayOf(1, 5, 4)
        )

        assertTrue(result.isEmpty())
    }
}
