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
) : CanvasOverlay(false) {
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 5, 9, 14)
    }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 38f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }

    init {
        setCanvasSize(1280, 720)
    }

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val timeMs = presentationTimeUs / 1_000L
        val cue = cues.firstOrNull { timeMs >= it.startMillis && timeMs < it.endMillis } ?: return
        val text = cue.text.take(120)
        val textWidth = 1120
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, textPaint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
            .setIncludePad(false)
            .setMaxLines(2)
            .build()
        val left = 80f
        val top = (720f - layout.height - 88f).coerceAtLeast(24f)
        val bottom = top + layout.height + 40f
        canvas.drawRoundRect(RectF(left, top, 1200f, bottom), 24f, 24f, backgroundPaint)
        canvas.save()
        canvas.translate(left + 40f, top + 20f)
        layout.draw(canvas)
        canvas.restore()
    }
}
