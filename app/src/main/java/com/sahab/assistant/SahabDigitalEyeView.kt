package com.sahab.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/** Abstract optical iris: a calm instrument lens, never a human or animal eye. */
internal class SahabDigitalEyeView(context: Context) : SahabAnimatedHologramView(context) {
    private val ice = 0xFFB9DCE0.toInt()
    private val blue = 0xFF679DB0.toInt()
    private val teal = 0xFF5BAFA7.toInt()
    private val silver = 0xFF9EB4BC.toInt()
    private val arcBounds = RectF()

    override fun drawDesign(canvas: Canvas, cx: Float, cy: Float, radius: Float, phase: Float, energy: Float) {
        val irisRadius = radius * (0.86f + energy * 0.025f)
        drawGlow(canvas, cx, cy, radius * 1.95f, blue, 28 + (energy * 20).toInt())

        drawCircle(canvas, cx, cy, radius * 1.42f, silver, 0.8f, 62)
        drawCircle(canvas, cx, cy, radius * 1.23f, blue, 1.0f, 92)
        drawRotatedOval(canvas, cx, cy, radius * 1.52f, radius * 0.62f, -18f + phase * 4f, silver, 0.85f, 74)

        // Instrument-style segmented outer bezel.
        arcBounds.set(cx - radius * 1.18f, cy - radius * 1.18f, cx + radius * 1.18f, cy + radius * 1.18f)
        strokePaint.color = ice
        strokePaint.alpha = 135
        strokePaint.strokeWidth = dp(1.4f)
        strokePaint.pathEffect = DashPathEffect(floatArrayOf(dp(13f), dp(8f)), phase * 7f)
        canvas.drawArc(arcBounds, phase * 9f, 238f, false, strokePaint)
        strokePaint.pathEffect = null

        // Fine iris rays are deliberately few and low-contrast.
        for (index in 0 until 36) {
            val angle = index * (2f * Math.PI.toFloat() / 36f) + phase * 0.12f
            val inner = radius * (0.94f + if (index % 3 == 0) 0.05f else 0f)
            val outer = radius * (1.08f + if (index % 3 == 0) 0.04f else 0f)
            drawLine(
                canvas,
                cx + cos(angle) * inner,
                cy + sin(angle) * inner,
                cx + cos(angle) * outer,
                cy + sin(angle) * outer,
                if (index % 3 == 0) teal else silver,
                if (index % 3 == 0) 1.15f else 0.65f,
                if (index % 3 == 0) 145 else 70
            )
        }

        drawGradientDisc(
            canvas, cx, cy, irisRadius,
            intArrayOf(0xD9C8E6E4.toInt(), 0xA66FA6B0.toInt(), 0xA52B5266.toInt(), 0xFF0B1C2B.toInt()),
            floatArrayOf(0f, 0.28f, 0.70f, 1f)
        )
        drawCircle(canvas, cx, cy, irisRadius * 0.84f, ice, 1.1f, 115)
        drawCircle(canvas, cx, cy, irisRadius * 0.67f, teal, 0.85f, 95)

        // Central aperture is an abstract lens pupil, not a biological eye.
        drawGradientDisc(
            canvas, cx, cy, irisRadius * 0.39f,
            intArrayOf(0xFFE1F3EF.toInt(), 0xFF6BAFB1.toInt(), 0xFF173B4D.toInt(), 0xFF091723.toInt()),
            floatArrayOf(0f, 0.24f, 0.72f, 1f)
        )
        drawGlow(canvas, cx, cy, irisRadius * 0.48f, teal, 22 + (energy * 24).toInt())
        drawCircle(canvas, cx, cy, irisRadius * 0.22f, ice, 0.9f, 112)
        drawDot(canvas, cx - irisRadius * 0.12f, cy - irisRadius * 0.16f, 2.2f, ice, 180)

        // A narrow scan sweep communicates analysis without flashing the whole screen.
        val scanY = cy + sin(phase * 0.72f) * irisRadius * 0.52f
        drawLine(canvas, cx - irisRadius * 0.80f, scanY, cx + irisRadius * 0.80f, scanY, teal, 1.0f, 65)

        drawWaveform(canvas, cx, cy + radius * 1.40f, radius, phase, energy, blue, 25)
    }
}
