package com.sahab.assistant

/**
 * Identity of the exact screenshot from which OCR coordinates were produced.
 * Window IDs are process-local and are compared only within this capture.
 */
internal data class ScreenOcrFrameIdentity(
    val packageName: String,
    val capturedAtMillis: Long,
    val interactionGeneration: Long,
    val windowIds: List<Int>,
    val imageWidth: Int,
    val imageHeight: Int
) {
    val isValid: Boolean
        get() = packageName.isNotBlank() &&
            capturedAtMillis >= 0L &&
            interactionGeneration >= 0L &&
            windowIds.all { it >= 0 } &&
            windowIds == windowIds.distinct().sorted() &&
            imageWidth > 0 && imageHeight > 0
}

/** OCR result coupled to the capture identity that owns its pixel coordinates. */
internal data class ScreenOcrFrame(
    val identity: ScreenOcrFrameIdentity,
    val result: OcrResult
)

/**
 * Rejects OCR from another package, window set, screen generation, timestamp or
 * bitmap geometry before its boxes can be fused with live screen evidence.
 */
internal object ScreenOcrFramePolicy {
    fun validatedResult(
        frame: ScreenOcrFrame?,
        snapshot: ScreenSemanticSnapshot,
        expectedInteractionGeneration: Long,
        geometry: ScreenImageGeometry
    ): OcrResult? {
        frame ?: return null
        val identity = frame.identity
        if (!geometry.isValid || !identity.isValid ||
            expectedInteractionGeneration < 0L ||
            identity.packageName != snapshot.packageName ||
            identity.capturedAtMillis != snapshot.capturedAtMillis ||
            identity.interactionGeneration != expectedInteractionGeneration ||
            identity.windowIds != snapshot.windows.map { it.id }.distinct().sorted() ||
            identity.imageWidth != geometry.imageWidth ||
            identity.imageHeight != geometry.imageHeight
        ) return null

        val result = frame.result
        if (result.failureMessage != null ||
            result.imageWidth != identity.imageWidth ||
            result.imageHeight != identity.imageHeight
        ) return null

        val validWords = result.words.asSequence()
            .take(OcrResult.MAX_WORDS)
            .filter { word ->
                val bounds = word.bounds
                word.text.isNotBlank() &&
                    bounds.isValid &&
                    bounds.left >= 0 && bounds.top >= 0 &&
                    bounds.right <= identity.imageWidth &&
                    bounds.bottom <= identity.imageHeight &&
                    word.confidence.isFinite() &&
                    word.confidence in 0f..100f
            }
            .toList()
        return result.copy(words = validWords)
    }
}
