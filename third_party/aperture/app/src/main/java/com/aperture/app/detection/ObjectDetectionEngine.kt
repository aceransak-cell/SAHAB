package com.aperture.app.detection

import android.graphics.RectF
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.DetectedObject
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.ObjectDetector
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Wraps ML Kit's Object Detection API for streaming camera frames.
 *
 * ML Kit returns coordinates in the **unrotated** image coordinate system.
 * This engine normalizes to [0..1] relative to the unrotated image dimensions
 * and passes through [imageWidth], [imageHeight], and [rotationDegrees] so the
 * overlay can apply the correct display-space transformation.
 *
 * Rules:
 * - Detections with no labels (unclassified) are **discarded** entirely.
 * - Detections with confidence < [MIN_CONFIDENCE] are **discarded**.
 * - The best label (highest confidence) within each object is kept.
 */
class ObjectDetectionEngine {

    companion object {
        /** Minimum classification confidence to render a detection. */
        const val MIN_CONFIDENCE = 0.40f
    }

    private val detector: ObjectDetector
    private val executor = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)
    private val isReleased = AtomicBoolean(false)

    /** Throttle: skip every N frames while still processing */
    private var frameSkipCounter = 0
    private var skipEveryNFrames = 2

    init {
        val options = ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableClassification()
            .enableMultipleObjects()
            .build()

        detector = ObjectDetection.getClient(options)
    }

    fun analyze(
        imageProxy: ImageProxy,
        onResults: (List<DetectionResult>) -> Unit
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

        detector.process(inputImage)
            .addOnSuccessListener { objects ->
                val results = mutableListOf<DetectionResult>()
                for (obj in objects) {
                    val box = obj.boundingBox

                    // Discard objects with no classification labels
                    if (obj.labels.isEmpty()) continue

                    val bestLabel = obj.labels.maxBy { it.confidence }

                    // Discard low-confidence classifications
                    if (bestLabel.confidence < MIN_CONFIDENCE) continue

                    val normalizedBox = RectF(
                        box.left / imgW,
                        box.top / imgH,
                        box.right / imgW,
                        box.bottom / imgH
                    )

                    results.add(
                        DetectionResult(
                            boundingBox = normalizedBox,
                            label = bestLabel.text,
                            confidence = bestLabel.confidence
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
            executor.shutdownNow()
            detector.close()
        }
    }
}
