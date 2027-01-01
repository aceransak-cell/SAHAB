package com.aperture.app.detection

import android.graphics.RectF
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Wraps ML Kit's Text Recognition (OCR) API for streaming camera frames.
 *
 * Applies several filtering rules to reduce false positives:
 * - Discards text blocks with confidence < [MIN_CONFIDENCE].
 * - Discards text shorter than [MIN_TEXT_LENGTH] characters (speckle/noise).
 * - Discards text blocks whose bounding box is extremely small (< [MIN_BOX_AREA] fraction of image).
 */
class TextRecognitionEngine {

    companion object {
        const val MIN_CONFIDENCE = 0.3f
        const val MIN_TEXT_LENGTH = 2
        const val MIN_BOX_AREA = 0.0005f  // 0.05% of total image area
        const val MAX_BOX_AREA = 0.85f    // Skip boxes that cover almost the whole frame (hallucination)
    }

    private val recognizer: TextRecognizer
    private val busy = AtomicBoolean(false)
    private val isReleased = AtomicBoolean(false)

    private var frameSkipCounter = 0
    private var skipEveryNFrames = 3

    init {
        recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    fun analyze(
        imageProxy: ImageProxy,
        onResults: (List<TextResult>) -> Unit
    ) {
        if (isReleased.get()) {
            imageProxy.close()
            return
        }

        if (busy.get()) {
            imageProxy.close()
            return
        }

        frameSkipCounter++
        if (frameSkipCounter % (skipEveryNFrames + 1) != 0) {
            imageProxy.close()
            return
        }

        @OptIn(ExperimentalGetImage::class)
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        val imgW = imageProxy.width.toFloat()
        val imgH = imageProxy.height.toFloat()

        busy.set(true)

        recognizer.process(inputImage)
            .addOnSuccessListener { visionText ->
                val results = mutableListOf<TextResult>()
                for (block in visionText.textBlocks) {
                    val box = block.boundingBox ?: continue

                    // Compute box area fraction
                    val boxW = (box.right - box.left) / imgW
                    val boxH = (box.bottom - box.top) / imgH
                    val areaFrac = boxW * boxH

                    // Discard tiny boxes (noise/sparkle)
                    if (areaFrac < MIN_BOX_AREA) continue

                    // Discard boxes that cover almost the whole frame (hallucination)
                    if (areaFrac > MAX_BOX_AREA) continue

                    val lines = block.lines
                    // Discard if no lines or average confidence is too low
                    if (lines.isEmpty()) continue
                    val avgConfidence = lines.map { it.confidence }.average().toFloat()
                    if (avgConfidence < MIN_CONFIDENCE) continue

                    val allText = lines.joinToString(" ") { it.text }.trim()
                    // Discard very short text (likely false positive)
                    if (allText.length < MIN_TEXT_LENGTH) continue
                    // Discard if text is just symbols/non-alphanumeric
                    if (!allText.any { it.isLetterOrDigit() }) continue

                    val normalizedBox = RectF(
                        box.left / imgW,
                        box.top / imgH,
                        box.right / imgW,
                        box.bottom / imgH
                    )

                    results.add(
                        TextResult(
                            boundingBox = normalizedBox,
                            text = allText,
                            confidence = avgConfidence
                        )
                    )
                }
                onResults(results)
            }
            .addOnCompleteListener {
                busy.set(false)
                imageProxy.close()
            }
    }

    fun setThrottle(skipEveryNFrames: Int) {
        this.skipEveryNFrames = skipEveryNFrames.coerceIn(0, 10)
    }

    fun stop() {
        if (isReleased.compareAndSet(false, true)) {
            recognizer.close()
        }
    }
}
