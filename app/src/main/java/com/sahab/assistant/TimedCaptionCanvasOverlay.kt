package com.sahab.assistant

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.graphics.Typeface
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay

/** Renders scene-local Arabic caption cues as a readable lower-third overlay. */
@OptIn(UnstableApi::class)
internal class TimedCaptionCanvasOverlay(
    private val cues: List<SrtCaptionWriter.Cue>
) : CanvasOverlay(true) {
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 5, 9, 14)
    }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 38f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val timeMs = presentationTimeUs / 1_000L
        val cue = cues.firstOrNull { timeMs >= it.startMillis && timeMs < it.endMillis } ?: return
        val text = cue.text.take(120)
        textPaint.textSize = (canvas.height * 0.052f).coerceIn(24f, 44f)
        val left = canvas.width * 0.06f
        val right = canvas.width * 0.94f
        val horizontalPadding = canvas.width * 0.035f
        val verticalPadding = canvas.height * 0.028f
        val textWidth = (right - left - horizontalPadding * 2).toInt().coerceAtLeast(160)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, textPaint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
            .setIncludePad(false)
            .build()
        val top = (canvas.height - layout.height - verticalPadding * 2 - canvas.height * 0.06f)
            .coerceAtLeast(canvas.height * 0.03f)
        val bottom = top + layout.height + verticalPadding * 2
        val corner = canvas.height * 0.025f
        canvas.drawRoundRect(RectF(left, top, right, bottom), corner, corner, backgroundPaint)
        canvas.save()
        canvas.translate(left + horizontalPadding, top + verticalPadding)
        layout.draw(canvas)
        canvas.restore()
    }
}
