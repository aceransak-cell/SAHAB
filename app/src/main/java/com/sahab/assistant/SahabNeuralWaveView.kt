package com.sahab.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Layered neural filaments flowing through a quiet central intelligence field. */
internal class SahabNeuralWaveView(context: Context) : SahabAnimatedHologramView(context) {
    private val mint = 0xFF86CFC4.toInt()
    private val ice = 0xFFB8E6E4.toInt()
    private val blue = 0xFF579BB2.toInt()
    private val muted = 0xFF376A7B.toInt()

    override fun drawDesign(canvas: Canvas, cx: Float, cy: Float, radius: Float, phase: Float, energy: Float) {
        val breathe = 1f + 0.025f * sin(phase * 0.8f)
        drawGlow(canvas, cx, cy, radius * 2.2f, blue, 27 + (energy * 20).toInt())
        drawGlow(canvas, cx, cy, radius * 0.82f, mint, 28 + (energy * 18).toInt())

        // A soft central nucleus gives the filaments a clear visual origin.
        drawGradientDisc(
            canvas, cx, cy, radius * 0.33f,
            intArrayOf(0xC9C5F1E9.toInt(), 0x765BABB2, 0x00345F70)
        )

        val strandCount = 17
        for (index in 0 until strandCount) {
            val lane = (index - (strandCount - 1) / 2f) / ((strandCount - 1) / 2f)
            val yOffset = lane * radius * 0.68f * breathe
            val amplitude = radius * (0.10f + 0.12f * (1f - kotlin.math.abs(lane))) *
                (0.42f + energy * 0.42f)
            val drift = phase * (if (index % 2 == 0) 0.65f else -0.52f) + index * 0.31f
            val startX = cx - radius * 1.30f
            val endX = cx + radius * 1.30f
            val color = when {
                index % 5 == 0 -> ice
                index % 3 == 0 -> mint
                else -> blue
            }

            path.reset()
            path.moveTo(startX, cy + yOffset + sin(drift) * amplitude * 0.28f)
            path.cubicTo(
                cx - radius * 0.72f,
                cy + yOffset + sin(drift + 0.9f) * amplitude,
                cx + radius * 0.54f,
                cy + yOffset + cos(drift + 0.4f) * amplitude,
                endX,
                cy + yOffset + sin(drift + 1.7f) * amplitude * 0.30f
            )
            strokePaint.color = color
            strokePaint.alpha = if (index % 4 == 0) 170 else 104
            strokePaint.strokeWidth = dp(if (index % 4 == 0) 1.45f else 0.85f)
            canvas.drawPath(path, strokePaint)
        }

        // Fine cross-currents form a subtle braided depth, never a particle cloud.
        for (index in 0 until 7) {
            val lane = (index - 3) / 3f
            val drift = phase * 0.44f + index * 0.74f
            path.reset()
            path.moveTo(cx - radius * 0.98f, cy + lane * radius * 0.46f)
            path.cubicTo(
                cx - radius * 0.42f,
                cy + lane * radius * 0.72f + sin(drift) * radius * 0.30f,
                cx + radius * 0.35f,
                cy + lane * radius * 0.70f - cos(drift) * radius * 0.26f,
                cx + radius * 0.98f,
                cy + lane * radius * 0.42f
            )
            strokePaint.color = if (index % 2 == 0) mint else ice
            strokePaint.alpha = 50 + (energy * 48).toInt()
            strokePaint.strokeWidth = dp(0.7f)
            canvas.drawPath(path, strokePaint)
        }

        // Moving highlights travel along selected strands as a quiet data-flow cue.
        for (index in 0 until 5) {
            val t = ((phase * 0.12f + index * 0.21f) % 1f)
            val x = cx - radius * 1.15f + t * radius * 2.30f
            val lane = (index - 2) / 2f
            val y = cy + lane * radius * 0.48f +
                sin(t * PI.toFloat() * 2f + phase + index) * radius * 0.12f
            drawDot(canvas, x, y, 1.5f, ice, 115 + (energy * 65).toInt())
        }

        drawWaveform(canvas, cx, cy + radius * 1.08f, radius, phase, energy, mint, 25)
    }
}
