package com.sahab.assistant

/**
 * Pure Kotlin decoder for the four outputs emitted by tools/vision/export_onnx.py.
 * Kept independent of Android and ONNX Runtime so its safety rules are JVM-testable.
 */
internal object ScreenOnnxOutputDecoder {
    private const val CLASS_COUNT = 300
    private const val MAX_REGIONS = 300
    private const val MIN_SCORE = 0.18f

    fun decodeRegionOutputs(
        boxes: FloatArray,
        scores: FloatArray,
        classIds: FloatArray,
        classLogits: FloatArray
    ): List<ScreenRawDetection> {
        if (boxes.size != MAX_REGIONS * 4 ||
            scores.size != MAX_REGIONS ||
            classIds.size != MAX_REGIONS ||
            classLogits.size != MAX_REGIONS * CLASS_COUNT
        ) return emptyList()

        val detections = ArrayList<ScreenRawDetection>()
        for (index in 0 until MAX_REGIONS) {
            val score = scores[index]
            val classIdValue = classIds[index]
            if (!score.isFinite() || score !in MIN_SCORE..1f ||
                !classIdValue.isFinite() || classIdValue != classIdValue.toInt().toFloat()
            ) continue
            val classIndex = classIdValue.toInt()
            if (classIndex !in 0 until CLASS_COUNT) continue

            val offset = index * 4
            val left = boxes[offset]
            val top = boxes[offset + 1]
            val right = boxes[offset + 2]
            val bottom = boxes[offset + 3]
            if (!left.isFinite() || !top.isFinite() ||
                !right.isFinite() || !bottom.isFinite()
            ) continue
            val bounds = ScreenElementBounds(
                left.toInt(), top.toInt(), right.toInt(), bottom.toInt()
            )
            if (!bounds.isValid) continue

            val logitsOffset = index * CLASS_COUNT
            val logits = classLogits.copyOfRange(
                logitsOffset, logitsOffset + CLASS_COUNT
            )
            if (logits.any { !it.isFinite() }) continue
            detections.add(
                ScreenRawDetection(
                    bounds = bounds,
                    confidence = score,
                    classIndex = classIndex,
                    classLogits = logits.toList()
                )
            )
        }
        return detections
    }
}
