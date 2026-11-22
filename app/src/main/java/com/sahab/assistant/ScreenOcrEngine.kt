package com.sahab.assistant

import android.content.Context
import android.graphics.Bitmap

/**
 * Parallel screen OCR: ML Kit contributes Latin-script text while Tesseract
 * remains responsible for Arabic, English and Russian. Results are fused
 * without allowing OCR evidence to authorize a screen action.
 */
object ScreenOcrEngine {
    fun recognize(
        context: Context,
        bitmap: Bitmap,
        callback: (OcrResult) -> Unit
    ) {
        if (bitmap.isRecycled) {
            callback(OcrResult("", emptyList(), 0, "صورة OCR غير صالحة"))
            return
        }
        val latinCopy = runCatching {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }.getOrNull()

        if (latinCopy == null) {
            ArabicOcrEngine.recognizeDetailed(context, bitmap, callback)
            return
        }

        val lock = Any()
        var latinResult: OcrResult? = null
        var multilingualResult: OcrResult? = null
        var completed = false

        fun publishIfReady() {
            val merged = synchronized(lock) {
                if (completed || latinResult == null || multilingualResult == null) return
                completed = true
                combine(multilingualResult!!, latinResult!!)
            }
            callback(merged)
        }

        ScreenMlKitLatinOcrEngine.recognize(latinCopy) { result ->
            if (!latinCopy.isRecycled) latinCopy.recycle()
            synchronized(lock) { latinResult = result }
            publishIfReady()
        }
        ArabicOcrEngine.recognizeDetailed(context, bitmap) { result ->
            synchronized(lock) { multilingualResult = result }
            publishIfReady()
        }
    }

    private fun combine(multilingual: OcrResult, latin: OcrResult): OcrResult {
        val successful = listOf(multilingual, latin).filter { it.failureMessage == null }
        val words = successful.flatMap { it.words }
            .asSequence()
            .filter { it.hasUsableGeometry }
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
        val text = successful.fold("") { accumulated, result ->
            ScreenTextFusion.merge(accumulated, result.text)
        }
        val confidences = words.map { it.confidence }.filter { it > 0f }
        val meanConfidence = if (confidences.isEmpty()) 0
            else confidences.average().toInt().coerceIn(0, 100)
        val failures = listOfNotNull(multilingual.failureMessage, latin.failureMessage)
        return OcrResult(
            text = text,
            words = words,
            meanConfidence = meanConfidence,
            failureMessage = if (successful.isEmpty() && failures.isNotEmpty()) {
                failures.joinToString("; ")
            } else null,
            imageWidth = maxOf(multilingual.imageWidth, latin.imageWidth),
            imageHeight = maxOf(multilingual.imageHeight, latin.imageHeight)
        )
    }
}
