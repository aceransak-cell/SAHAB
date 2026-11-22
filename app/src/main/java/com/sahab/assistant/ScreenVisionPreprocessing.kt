package com.sahab.assistant

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Reversible letterbox transform. Model boxes are mapped back to original screenshot
 * pixels without stretching the screen or shifting touch coordinates.
 */
internal data class ScreenLetterboxTransform(
    val sourceWidth: Int,
    val sourceHeight: Int,
    val inputWidth: Int,
    val inputHeight: Int,
    val scale: Float,
    val paddingLeft: Int,
    val paddingTop: Int,
    val resizedWidth: Int,
    val resizedHeight: Int
) {
    val isValid: Boolean
        get() = sourceWidth > 0 && sourceHeight > 0 && inputWidth > 0 && inputHeight > 0 &&
            scale.isFinite() && scale > 0f && resizedWidth > 0 && resizedHeight > 0 &&
            paddingLeft >= 0 && paddingTop >= 0 &&
            paddingLeft + resizedWidth <= inputWidth &&
            paddingTop + resizedHeight <= inputHeight

    fun modelRectToSource(rect: ScreenElementBounds): ScreenElementBounds? {
        if (!isValid || !rect.isValid) return null
        val mapped = ScreenElementBounds(
            left = ((rect.left - paddingLeft) / scale).toInt(),
            top = ((rect.top - paddingTop) / scale).toInt(),
            right = ((rect.right - paddingLeft) / scale).toInt(),
            bottom = ((rect.bottom - paddingTop) / scale).toInt()
        )
        val clipped = ScreenElementBounds(
            left = mapped.left.coerceIn(0, sourceWidth),
            top = mapped.top.coerceIn(0, sourceHeight),
            right = mapped.right.coerceIn(0, sourceWidth),
            bottom = mapped.bottom.coerceIn(0, sourceHeight)
        )
        return clipped.takeIf { it.isValid }
    }

    companion object {
        fun create(
            sourceWidth: Int,
            sourceHeight: Int,
            inputWidth: Int,
            inputHeight: Int
        ): ScreenLetterboxTransform? {
            if (sourceWidth <= 0 || sourceHeight <= 0 || inputWidth <= 0 || inputHeight <= 0) {
                return null
            }
            val scale = min(
                inputWidth.toFloat() / sourceWidth,
                inputHeight.toFloat() / sourceHeight
            )
            val resizedWidth = (sourceWidth * scale).roundToInt().coerceIn(1, inputWidth)
            val resizedHeight = (sourceHeight * scale).roundToInt().coerceIn(1, inputHeight)
            val paddingLeft = (inputWidth - resizedWidth) / 2
            val paddingTop = (inputHeight - resizedHeight) / 2
            return ScreenLetterboxTransform(
                sourceWidth = sourceWidth,
                sourceHeight = sourceHeight,
                inputWidth = inputWidth,
                inputHeight = inputHeight,
                scale = scale,
                paddingLeft = paddingLeft,
                paddingTop = paddingTop,
                resizedWidth = resizedWidth,
                resizedHeight = resizedHeight
            )
        }
    }
}

internal data class PreparedScreenImage(
    val bitmap: Bitmap,
    val transform: ScreenLetterboxTransform
)

/** Bounded, aspect-preserving screenshot preparation for an on-device detector. */
internal object ScreenVisionPreprocessor {
    const val DEFAULT_INPUT_SIZE = 960
    private const val MAX_SOURCE_PIXELS = 16_000_000L
    private const val MAX_INPUT_PIXELS = 2_000_000L
    private const val LETTERBOX_COLOR = 0xFF727272.toInt()

    fun prepare(
        source: Bitmap,
        inputWidth: Int = DEFAULT_INPUT_SIZE,
        inputHeight: Int = DEFAULT_INPUT_SIZE
    ): PreparedScreenImage? {
        if (source.isRecycled || source.width <= 0 || source.height <= 0 ||
            source.width.toLong() * source.height > MAX_SOURCE_PIXELS ||
            inputWidth <= 0 || inputHeight <= 0 ||
            inputWidth.toLong() * inputHeight > MAX_INPUT_PIXELS
        ) return null

        val transform = ScreenLetterboxTransform.create(
            source.width, source.height, inputWidth, inputHeight
        ) ?: return null

        val output = Bitmap.createBitmap(inputWidth, inputHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(LETTERBOX_COLOR)
        val destination = Rect(
            transform.paddingLeft,
            transform.paddingTop,
            transform.paddingLeft + transform.resizedWidth,
            transform.paddingTop + transform.resizedHeight
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, null, destination, paint)
        return PreparedScreenImage(output, transform)
    }
}
