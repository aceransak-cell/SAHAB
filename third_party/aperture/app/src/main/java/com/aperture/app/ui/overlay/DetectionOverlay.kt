package com.aperture.app.ui.overlay

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import android.graphics.Paint as AndroidPaint
import com.aperture.app.detection.DetectionEvent
import com.aperture.app.detection.DetectionResult
import com.aperture.app.detection.TextResult
import com.aperture.app.ui.theme.DetectionColors
import kotlin.math.max
import kotlin.math.min

/**
 * Overlays bounding boxes + labels on top of the camera preview.
 *
 * Handles two critical coordinate transformations that the original code missed:
 *
 * 1. **Rotation mapping:** ML Kit returns coordinates in the **unrotated** sensor
 *    frame, but the display is rotated (typically 90° for portrait). This applies
 *    the correct rotation so boxes match what the user sees.
 *
 * 2. **FILL_CENTER crop:** [PreviewView] with [ScaleType.FILL_CENTER] crops the
 *    image to fill the viewport. The visible region is a center-cropped portion
 *    of the rotated image. This computes the correct offset and scale.
 */
@Composable
fun DetectionOverlay(
    detectionEvent: DetectionEvent,
    modifier: Modifier = Modifier,
    boxStrokeWidthDp: Float = 3f
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        when (detectionEvent) {
            is DetectionEvent.Object -> {
                val mapper = CoordinateMapper(
                    imgWidth = detectionEvent.imageWidth,
                    imgHeight = detectionEvent.imageHeight,
                    rotationDegrees = detectionEvent.rotationDegrees,
                    canvasWidth = size.width,
                    canvasHeight = size.height
                )
                detectionEvent.results.forEachIndexed { index, result ->
                    val mappedBox = mapper.mapRect(result.boundingBox)
                    drawDetectionBox(
                        result = result,
                        mappedBox = mappedBox,
                        color = DetectionColors[index % DetectionColors.size],
                        strokeWidth = boxStrokeWidthDp
                    )
                }
            }
            is DetectionEvent.Text -> {
                val mapper = CoordinateMapper(
                    imgWidth = detectionEvent.imageWidth,
                    imgHeight = detectionEvent.imageHeight,
                    rotationDegrees = detectionEvent.rotationDegrees,
                    canvasWidth = size.width,
                    canvasHeight = size.height
                )
                detectionEvent.results.forEachIndexed { index, result ->
                    val mappedBox = mapper.mapRect(result.boundingBox)
                    drawTextBox(
                        result = result,
                        mappedBox = mappedBox,
                        color = DetectionColors[index % DetectionColors.size],
                        strokeWidth = boxStrokeWidthDp
                    )
                }
            }
            DetectionEvent.None -> { /* nothing to draw */ }
        }
    }
}

/**
 * Handles the two-step coordinate transformation:
 * 1. Rotate from sensor space → display (portrait) space
 * 2. Crop to FILL_CENTER viewport
 *
 * All I/O coordinates are in **canvas pixels**.
 */
private class CoordinateMapper(
    private val imgWidth: Int,
    private val imgHeight: Int,
    private val rotationDegrees: Int,
    private val canvasWidth: Float,
    private val canvasHeight: Float
) {
    private val fw: Float  // "virtual" width after rotation
    private val fh: Float  // "virtual" height after rotation

    init {
        val isRotated = rotationDegrees == 90 || rotationDegrees == 270
        fw = if (isRotated) imgHeight.toFloat() else imgWidth.toFloat()
        fh = if (isRotated) imgWidth.toFloat() else imgHeight.toFloat()
    }

    /**
     * Maps a normalized bounding box from sensor coordinates to canvas (display) pixels.
     *
     * Step 1 — Rotate: Sensor normalized (u,v) → display normalized (u',v')
     *   CameraX rotationDegrees = CW rotation to make image upright.
     *   90° CW:  u' = 1 - v,     v' = u
     *   180° CW: u' = 1 - u,     v' = 1 - v
     *   270° CW: u' = v,         v' = 1 - u
     *   0°:      u' = u,         v' = v
     *
     * Step 2 — FILL_CENTER crop: The image aspect ratio may not match the canvas.
     *   We compute the visible normalized region and clip/scale accordingly.
     *
     * Step 3 — Scale: display normalized → canvas pixels.
     */
    fun mapRect(normBox: RectF): RectF {
        // --- Step 1: Rotate the normalized corners ---
        val (lu, lv) = rotate(normBox.left, normBox.top, rotationDegrees)
        val (ru, rv) = rotate(normBox.right, normBox.bottom, rotationDegrees)

        val rotLeft = min(lu, ru)
        val rotTop = min(lv, rv)
        val rotRight = max(lu, ru)
        val rotBottom = max(lv, rv)

        // --- Step 2: FILL_CENTER crop ---
        // The "full frame" in rotated normalized coords has aspect fw/fh.
        // The canvas has aspect canvasWidth/canvasHeight.
        // FILL_CENTER scales so the entire canvas is filled; excess is cropped.
        val frameAspect = fw / fh
        val canvasAspect = canvasWidth / canvasHeight

        var cropLeft = 0f
        var cropTop = 0f
        var cropWidth = 1f
        var cropHeight = 1f

        if (frameAspect > canvasAspect) {
            // Image is wider (relative to height) than canvas → crop left/right
            val visibleWidth = canvasAspect / frameAspect  // fraction of image width visible
            cropLeft = (1f - visibleWidth) / 2f
            cropWidth = visibleWidth
        } else {
            // Image is taller → crop top/bottom
            val visibleHeight = frameAspect / canvasAspect
            cropTop = (1f - visibleHeight) / 2f
            cropHeight = visibleHeight
        }

        // Clip the rotated box to the visible crop region
        val clippedLeft = rotLeft.coerceIn(cropLeft, cropLeft + cropWidth)
        val clippedTop = rotTop.coerceIn(cropTop, cropTop + cropHeight)
        val clippedRight = rotRight.coerceIn(cropLeft, cropLeft + cropWidth)
        val clippedBottom = rotBottom.coerceIn(cropTop, cropTop + cropHeight)

        // --- Step 3: Scale to canvas pixels ---
        if (clippedRight <= clippedLeft || clippedBottom <= clippedTop) {
            return RectF(0f, 0f, 0f, 0f)  // degenerate — outside visible area
        }

        // Remap from crop-region normalized [0..1] to canvas pixels
        val pxLeft = ((clippedLeft - cropLeft) / cropWidth) * canvasWidth
        val pxTop = ((clippedTop - cropTop) / cropHeight) * canvasHeight
        val pxRight = ((clippedRight - cropLeft) / cropWidth) * canvasWidth
        val pxBottom = ((clippedBottom - cropTop) / cropHeight) * canvasHeight

        return RectF(pxLeft, pxTop, pxRight, pxBottom)
    }

    private fun rotate(u: Float, v: Float, deg: Int): Pair<Float, Float> {
        return when (deg) {
            // CameraX rotationDegrees = clockwise rotation to make image upright
            // 90° CW: sensor point (x,y) → display (H-y, x) → normalized (1-v, u)
            90 -> Pair(1f - v, u)
            // 180° CW: (x,y) → (W-x, H-y) → (1-u, 1-v)
            180 -> Pair(1f - u, 1f - v)
            // 270° CW = 90° CCW: (x,y) → (y, W-x) → (v, 1-u)
            270 -> Pair(v, 1f - u)
            // 0° — no rotation
            else -> Pair(u, v)
        }
    }
}

// ---- Drawing functions --------------------------------------------------

private fun DrawScope.drawDetectionBox(
    result: DetectionResult,
    mappedBox: RectF,
    color: Color,
    strokeWidth: Float
) {
    if (mappedBox.width() <= 0f || mappedBox.height() <= 0f) return

    val dpStroke = strokeWidth * density

    // Semi-transparent fill
    drawRect(
        color = color.copy(alpha = 0.12f),
        topLeft = Offset(mappedBox.left, mappedBox.top),
        size = Size(mappedBox.width(), mappedBox.height())
    )

    // Solid border
    drawRect(
        color = color,
        topLeft = Offset(mappedBox.left, mappedBox.top),
        size = Size(mappedBox.width(), mappedBox.height()),
        style = Stroke(width = dpStroke)
    )

    // Corner accents
    val cornerLen = min(mappedBox.width(), mappedBox.height()) * 0.15f
    if (cornerLen > 4f) {
        drawCornerLine(color, Offset(mappedBox.left, mappedBox.top),
            Offset(mappedBox.left + cornerLen, mappedBox.top), dpStroke)
        drawCornerLine(color, Offset(mappedBox.left, mappedBox.top),
            Offset(mappedBox.left, mappedBox.top + cornerLen), dpStroke)
        drawCornerLine(color, Offset(mappedBox.right, mappedBox.top),
            Offset(mappedBox.right - cornerLen, mappedBox.top), dpStroke)
        drawCornerLine(color, Offset(mappedBox.right, mappedBox.top),
            Offset(mappedBox.right, mappedBox.top + cornerLen), dpStroke)
        drawCornerLine(color, Offset(mappedBox.left, mappedBox.bottom),
            Offset(mappedBox.left + cornerLen, mappedBox.bottom), dpStroke)
        drawCornerLine(color, Offset(mappedBox.left, mappedBox.bottom),
            Offset(mappedBox.left, mappedBox.bottom - cornerLen), dpStroke)
        drawCornerLine(color, Offset(mappedBox.right, mappedBox.bottom),
            Offset(mappedBox.right - cornerLen, mappedBox.bottom), dpStroke)
        drawCornerLine(color, Offset(mappedBox.right, mappedBox.bottom),
            Offset(mappedBox.right, mappedBox.bottom - cornerLen), dpStroke)
    }

    // Label chip above the box
    val labelText = buildString {
        append(result.label ?: "Object")
        append(" ")
        append((result.confidence * 100).toInt())
        append("%")
    }

    val androidPaint = AndroidPaint().apply {
        this.color = android.graphics.Color.WHITE
        textSize = 11f * density
        isAntiAlias = true
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    val textWidth = androidPaint.measureText(labelText)
    val labelH = androidPaint.textSize * 1.4f
    val labelW = textWidth + 8f * density
    val labelPadding = 4f * density

    val chipLeft = mappedBox.left
    val chipTop = (mappedBox.top - labelH - 4f * density).coerceAtLeast(0f)

    // Background chip
    drawRoundRect(
        color = color.copy(alpha = 0.85f),
        topLeft = Offset(chipLeft, chipTop),
        size = Size(labelW, labelH),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f * density, 6f * density)
    )

    // Text
    drawContext.canvas.nativeCanvas.drawText(
        labelText,
        chipLeft + labelPadding,
        chipTop + androidPaint.textSize + labelPadding * 0.5f,
        androidPaint
    )
}

private fun DrawScope.drawTextBox(
    result: TextResult,
    mappedBox: RectF,
    color: Color,
    strokeWidth: Float
) {
    if (mappedBox.width() <= 0f || mappedBox.height() <= 0f) return

    val dpStroke = strokeWidth * density

    // Semi-transparent fill
    drawRect(
        color = color.copy(alpha = 0.10f),
        topLeft = Offset(mappedBox.left, mappedBox.top),
        size = Size(mappedBox.width(), mappedBox.height())
    )

    // Dashed border (distinguishes OCR from object detection)
    drawRect(
        color = color,
        topLeft = Offset(mappedBox.left, mappedBox.top),
        size = Size(mappedBox.width(), mappedBox.height()),
        style = Stroke(
            width = dpStroke,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f * density, 6f * density), 0f)
        )
    )

    // Text label
    val textSnippet = if (result.text.length > 35) result.text.take(32) + "…" else result.text

    val androidPaint = AndroidPaint().apply {
        this.color = android.graphics.Color.WHITE
        textSize = 10f * density
        isAntiAlias = true
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    val textWidth = androidPaint.measureText(textSnippet)
    val labelH = androidPaint.textSize * 1.4f
    val labelW = textWidth + 8f * density
    val labelPadding = 4f * density

    val chipLeft = mappedBox.left
    val chipTop = (mappedBox.top - labelH - 4f * density).coerceAtLeast(0f)

    drawRoundRect(
        color = color.copy(alpha = 0.85f),
        topLeft = Offset(chipLeft, chipTop),
        size = Size(labelW, labelH),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f * density, 4f * density)
    )

    drawContext.canvas.nativeCanvas.drawText(
        textSnippet,
        chipLeft + labelPadding,
        chipTop + androidPaint.textSize + labelPadding * 0.5f,
        androidPaint
    )
}

private fun DrawScope.drawCornerLine(color: Color, from: Offset, to: Offset, strokeWidth: Float) {
    drawLine(color, from, to, strokeWidth)
}
