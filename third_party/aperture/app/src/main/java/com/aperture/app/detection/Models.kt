package com.aperture.app.detection

import android.graphics.RectF

/**
 * Union type representing what the detector found on a frame.
 */
sealed class DetectionEvent {
    data class Object(
        val results: List<DetectionResult>,
        val imageWidth: Int,
        val imageHeight: Int,
        val rotationDegrees: Int
    ) : DetectionEvent()

    data class Text(
        val results: List<TextResult>,
        val imageWidth: Int,
        val imageHeight: Int,
        val rotationDegrees: Int
    ) : DetectionEvent()

    data object None : DetectionEvent()
}

/**
 * A single detected object from ML Kit object detection.
 *
 * @param boundingBox Normalized [0..1] relative to the **unrotated** image dimensions.
 * @param label Detected class label (e.g. "Person", "Bottle"), null if unclassified.
 * @param confidence Confidence score 0..1. Detections below a threshold should be filtered out.
 */
data class DetectionResult(
    val boundingBox: RectF,
    val label: String?,
    val confidence: Float
)

/**
 * A single detected text block from ML Kit text recognition.
 *
 * @param boundingBox Normalized [0..1] relative to the **unrotated** image dimensions.
 * @param text The recognized text string.
 * @param confidence Average confidence of constituent text lines 0..1.
 */
data class TextResult(
    val boundingBox: RectF,
    val text: String,
    val confidence: Float
)

enum class DetectionMode {
    OBJECT_DETECTION,
    TEXT_RECOGNITION
}
