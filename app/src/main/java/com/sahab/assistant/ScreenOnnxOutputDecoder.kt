package com.sahab.assistant

/**
 * Pure Kotlin decoder for the compact one-class NAV_001 YOLOv8 ONNX pilot.
 * Output is [1,5,N] or [1,N,5]: cx, cy, width, height, class score.
 */
internal object ScreenOnnxOutputDecoder {
    private const val MAX_CANDIDATES = 25_000
    private const val MIN_SCORE = 0.18f

    fun decodeNav001(
        values: FloatArray,
        shape: LongArray
    ): List<ScreenRawDetection> {
        if (shape.size != 3 || shape[0] != 1L) return emptyList()
        val channelFirst = shape[1] == 5L
        if (!channelFirst && shape[2] != 5L) return emptyList()
        val candidateCount = (if (channelFirst) shape[2] else shape[1]).toInt()
        if (candidateCount <= 0 || candidateCount > MAX_CANDIDATES ||
            values.size != candidateCount * 5
        ) return emptyList()

        fun value(candidate: Int, channel: Int): Float =
            if (channelFirst) values[channel * candidateCount + candidate]
            else values[candidate * 5 + channel]

        val detections = ArrayList<ScreenRawDetection>()
        for (index in 0 until candidateCount) {
            val centerX = value(index, 0)
            val centerY = value(index, 1)
            val width = value(index, 2)
            val height = value(index, 3)
            val score = value(index, 4)
            if (!centerX.isFinite() || !centerY.isFinite() ||
                !width.isFinite() || !height.isFinite() ||
                !score.isFinite() || score !in MIN_SCORE..1f ||
                width <= 0f || height <= 0f
            ) continue

            val bounds = ScreenElementBounds(
                (centerX - width / 2f).toInt(),
                (centerY - height / 2f).toInt(),
                (centerX + width / 2f).toInt(),
                (centerY + height / 2f).toInt()
            )
            if (!bounds.isValid) continue
            detections.add(
                ScreenRawDetection(
                    bounds = bounds,
                    confidence = score,
                    classIndex = 0
                )
            )
        }
        return detections
    }
}
