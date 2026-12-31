package com.sahab.assistant

/** Keeps OCR text and pixel boxes from contributing unless the backend used the exact source image. */
internal object ScreenOcrWordGeometryPolicy {
    fun validResults(
        results: List<OcrResult>,
        sourceWidth: Int,
        sourceHeight: Int
    ): List<OcrResult> {
        if (sourceWidth <= 0 || sourceHeight <= 0) return emptyList()
        return results.filter { result ->
            result.failureMessage == null &&
                result.imageWidth == sourceWidth &&
                result.imageHeight == sourceHeight
        }
    }

    fun validWords(
        results: List<OcrResult>,
        sourceWidth: Int,
        sourceHeight: Int
    ): List<OcrWord> {
        if (sourceWidth <= 0 || sourceHeight <= 0) return emptyList()
        return validResults(results, sourceWidth, sourceHeight)
            .asSequence()
            .flatMap { it.words.asSequence() }
            .filter { word ->
                val bounds = word.bounds
                word.hasUsableGeometry &&
                    bounds.left >= 0 && bounds.top >= 0 &&
                    bounds.right <= sourceWidth && bounds.bottom <= sourceHeight &&
                    word.confidence.isFinite() && word.confidence in 0f..100f
            }
            .distinctBy { word ->
                listOf(
                    word.text.trim().lowercase(),
                    word.bounds.left / 3,
                    word.bounds.top / 3,
                    word.bounds.right / 3,
                    word.bounds.bottom / 3
                )
            }
            .take(OcrResult.MAX_WORDS)
            .toList()
    }
}
