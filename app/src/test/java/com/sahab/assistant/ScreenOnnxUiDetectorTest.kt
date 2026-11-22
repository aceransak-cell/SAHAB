package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenOnnxUiDetectorTest {

    @Test
    fun decodesExportedFasterRcnnRegionOutputs() {
        val boxes = FloatArray(300 * 4)
        val scores = FloatArray(300)
        val classIds = FloatArray(300)
        val logits = FloatArray(300 * 300)

        boxes[0] = 40f
        boxes[1] = 50f
        boxes[2] = 240f
        boxes[3] = 150f
        scores[0] = 0.96f
        classIds[0] = 0f
        logits[0] = 5f

        val second = 1
        boxes[second * 4] = 300f
        boxes[second * 4 + 1] = 310f
        boxes[second * 4 + 2] = 500f
        boxes[second * 4 + 3] = 520f
        scores[second] = 0.88f
        classIds[second] = 299f
        logits[second * 300 + 299] = 6f

        val result = ScreenOnnxOutputDecoder.decodeRegionOutputs(
            boxes = boxes,
            scores = scores,
            classIds = classIds,
            classLogits = logits
        )

        assertEquals(2, result.size)
        assertEquals(0, result[0].classIndex)
        assertEquals(299, result[1].classIndex)
        assertEquals(40, result[0].bounds.left)
        assertEquals(50, result[0].bounds.top)
        assertEquals(240, result[0].bounds.right)
        assertEquals(150, result[0].bounds.bottom)
        assertEquals(300, result[1].bounds.left)
    }

    @Test
    fun rejectsMalformedOutputLengths() {
        val result = ScreenOnnxOutputDecoder.decodeRegionOutputs(
            boxes = FloatArray(4),
            scores = FloatArray(1),
            classIds = FloatArray(1),
            classLogits = FloatArray(300)
        )

        assertTrue(result.isEmpty())
    }

    @Test
    fun rejectsInvalidScoresClassIdsAndCoordinates() {
        val boxes = FloatArray(300 * 4)
        val scores = FloatArray(300)
        val classIds = FloatArray(300)
        val logits = FloatArray(300 * 300)

        scores[0] = 0.9f
        classIds[0] = 300f
        boxes[0] = 10f
        boxes[1] = 10f
        boxes[2] = 50f
        boxes[3] = 50f

        scores[1] = 0.9f
        classIds[1] = 1f
        boxes[4] = Float.NaN
        boxes[5] = 10f
        boxes[6] = 50f
        boxes[7] = 50f

        scores[2] = 0.1f
        classIds[2] = 2f
        boxes[8] = 10f
        boxes[9] = 10f
        boxes[10] = 50f
        boxes[11] = 50f

        val result = ScreenOnnxOutputDecoder.decodeRegionOutputs(
            boxes = boxes,
            scores = scores,
            classIds = classIds,
            classLogits = logits
        )

        assertTrue(result.isEmpty())
    }
}
