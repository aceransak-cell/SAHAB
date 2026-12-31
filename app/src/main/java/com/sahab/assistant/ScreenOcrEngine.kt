package com.sahab.assistant

import android.content.Context
import android.graphics.Bitmap

/**
 * Parallel screen OCR: ML Kit contributes Latin-script text while Tesseract
 * recognizes Arabic, English, and Russian. Results are fused without allowing
 * OCR evidence to authorize a screen action.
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
        val imageWidth = bitmap.width
        val imageHeight = bitmap.height
        if (imageWidth <= 0 || imageHeight <= 0) {
            callback(OcrResult("", emptyList(), 0, "أبعاد صورة OCR غير صالحة"))
            return
        }
        val latinCopy = runCatching {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }.getOrNull()

        if (latinCopy == null) {
            ArabicOcrEngine.recognizeDetailed(context, bitmap) { result ->
                callback(
                    OcrEngineResultFusion.combine(
                        multilingual = result,
                        latin = OcrResult(
                            text = "",
                            words = emptyList(),
                            meanConfidence = 0,
                            failureMessage = "ML Kit bitmap copy unavailable",
                            imageWidth = imageWidth,
                            imageHeight = imageHeight
                        ),
                        imageWidth = imageWidth,
                        imageHeight = imageHeight
                    )
                )
            }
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
                OcrEngineResultFusion.combine(
                    multilingual = multilingualResult!!,
                    latin = latinResult!!,
                    imageWidth = imageWidth,
                    imageHeight = imageHeight
                )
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

}
