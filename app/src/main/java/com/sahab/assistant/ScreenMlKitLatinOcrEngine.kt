package com.sahab.assistant

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Optional Latin-script OCR backend.
 *
 * ML Kit's Google Play services Latin recognizer is not an Arabic or Cyrillic recognizer.
 * Keep ArabicOcrEngine/CameraOcrEngine as the multilingual fallback and source
 * of Arabic/Russian text. The supplied Bitmap remains owned by the caller.
 */
object ScreenMlKitLatinOcrEngine {
    private val mainHandler = Handler(Looper.getMainLooper())

    fun recognize(bitmap: Bitmap, callback: (OcrResult) -> Unit) {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            mainHandler.post {
                callback(OcrResult("", emptyList(), 0, "صورة OCR غير صالحة"))
            }
            return
        }

        val width = bitmap.width
        val height = bitmap.height
        val recognizer = runCatching {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        }.getOrElse { error ->
            mainHandler.post {
                callback(
                    OcrResult(
                        "", emptyList(), 0,
                        error.message ?: "خدمة ML Kit OCR غير متاحة",
                        width, height
                    )
                )
            }
            return
        }
        val task = runCatching {
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
        }.getOrElse { error ->
            recognizer.close()
            mainHandler.post {
                callback(OcrResult("", emptyList(), 0, error.message ?: "تعذر تشغيل ML Kit OCR", width, height))
            }
            return
        }

        task.addOnSuccessListener { visionText ->
            val words = visionText.textBlocks
                .asSequence()
                .flatMap { it.lines.asSequence() }
                .flatMap { it.elements.asSequence() }
                .mapNotNull { element ->
                    val bounds = element.boundingBox ?: return@mapNotNull null
                    if (element.text.isBlank() || bounds.width() <= 0 || bounds.height() <= 0) {
                        return@mapNotNull null
                    }
                    OcrWord(
                        text = element.text,
                        bounds = OcrBounds(bounds.left, bounds.top, bounds.right, bounds.bottom),
                        confidence = (element.confidence ?: 0f).let { score ->
                            if (score in 0f..1f) score * 100f else score
                        }.coerceIn(0f, 100f)
                    )
                }
                .take(OcrResult.MAX_WORDS)
                .toList()
            val confidences = words.map { it.confidence }.filter { it > 0f }
            val meanConfidence = if (confidences.isEmpty()) 0
                else confidences.average().toInt().coerceIn(0, 100)
            mainHandler.post {
                callback(
                    OcrResult(
                        text = visionText.text.trim(),
                        words = words,
                        meanConfidence = meanConfidence,
                        imageWidth = width,
                        imageHeight = height
                    )
                )
            }
        }.addOnFailureListener { error ->
            mainHandler.post {
                callback(
                    OcrResult(
                        text = "",
                        words = emptyList(),
                        meanConfidence = 0,
                        failureMessage = error.message ?: "فشل ML Kit OCR",
                        imageWidth = width,
                        imageHeight = height
                    )
                )
            }
        }.addOnCompleteListener {
            recognizer.close()
        }
    }
}
