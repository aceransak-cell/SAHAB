package com.sahab.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/** Translucent liquid-glass plasma body with slow internal currents and soft surface ripples. */
internal class SahabLiquidPlasmaView(context: Context) : SahabAnimatedHologramView(context) {
    private val seaGlass = 0xFF78C9BB.toInt()
    private val frost = 0xFFC5E7DD.toInt()
    private val deepTeal = 0xFF286B70.toInt()
    private val blue = 0xFF4B91A8.toInt()

    override fun drawDesign(canvas: Canvas, cx: Float, cy: Float, radius: Float, phase: Float, energy: Float) {
        val swell = 1f + 0.035f * sin(phase * 1.1f) * (0.5f + energy)
        val rx = radius * 1.08f * swell
        val ry = radius * 1.16f * (1f - 0.018f * sin(phase * 0.8f))

        drawGlow(canvas, cx, cy, radius * 2.05f, seaGlass, 29 + (energy * 24).toInt())

        // Organic glass envelope. Its contour changes slowly rather than vibrating.
        path.reset()
        path.moveTo(cx, cy - ry)
        path.cubicTo(cx + rx * 0.72f, cy - ry * 1.02f, cx + rx * 1.18f, cy - ry * 0.28f, cx + rx * 0.92f, cy + ry * 0.20f)
        path.cubicTo(cx + rx * 0.82f, cy + ry * 0.92f, cx + rx * 0.20f, cy + ry * 1.08f, cx - rx * 0.28f, cy + ry * 0.94f)
        path.cubicTo(cx - rx * 1.04f, cy + ry * 0.78f, cx - rx * 1.16f, cy + ry * 0.10f, cx - rx * 0.86f, cy - ry * 0.42f)
        path.cubicTo(cx - rx * 0.58f, cy - ry * 0.96f, cx - rx * 0.20f, cy - ry * 1.06f, cx, cy - ry)
        path.close()

        fillPaint.shader = RadialGradient(
            cx - rx * 0.30f, cy - ry * 0.34f, radius * 1.85f,
            intArrayOf(0xBDE2F5E8.toInt(), 0x8B62B6B1.toInt(), 0xA82A6978.toInt(), 0xA50C2536.toInt()),
            floatArrayOf(0f, 0.38f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, fillPaint)
        fillPaint.shader = null
        strokePaint.color = frost
        strokePaint.alpha = 112
        strokePaint.strokeWidth = dp(1.05f)
        canvas.drawPath(path, strokePaint)

        // A second inner contour creates the appearance of a thick polished membrane.
        canvas.save()
        canvas.scale(0.78f, 0.78f, cx, cy)
        strokePaint.color = seaGlass
        strokePaint.alpha = 82
        strokePaint.strokeWidth = dp(1.0f)
        canvas.drawPath(path, strokePaint)
        canvas.restore()

        // Three slow liquid currents curl inside the translucent body.
        for (index in 0 until 3) {
            val direction = if (index % 2 == 0) 1f else -1f
            val angle = phase * 0.55f * direction + index * 2.1f
            val scale = 0.34f + index * 0.15f
            path.reset()
            path.moveTo(cx - rx * scale, cy + sin(angle) * ry * 0.18f)
            path.cubicTo(
                cx - rx * 0.82f * scale,
                cy - ry * 0.76f * scale,
                cx + rx * 0.92f * scale,
                cy - ry * 0.54f * scale + cos(angle) * ry * 0.20f,
                cx + rx * 0.28f * scale,
                cy + ry * 0.58f * scale
            )
            strokePaint.color = if (index == 1) frost else seaGlass
            strokePaint.alpha = 72 + (energy * 50).toInt()
            strokePaint.strokeWidth = dp(if (index == 1) 1.8f else 1.1f)
            canvas.drawPath(path, strokePaint)
        }

        // Soft specular highlight, intentionally dim to avoid a harsh white hotspot.
        fillPaint.shader = LinearGradient(
            cx - rx * 0.62f, cy - ry * 0.72f,
            cx + rx * 0.22f, cy + ry * 0.08f,
            intArrayOf(0x4FEFFFF0, 0x00EFFFF0),
            null,
            Shader.TileMode.CLAMP
        )
        path.reset()
        path.moveTo(cx - rx * 0.58f, cy - ry * 0.56f)
        path.cubicTo(cx - rx * 0.12f, cy - ry * 0.95f, cx + rx * 0.38f, cy - ry * 0.70f, cx + rx * 0.54f, cy - ry * 0.36f)
        path.cubicTo(cx + rx * 0.08f, cy - ry * 0.58f, cx - rx * 0.22f, cy - ry * 0.44f, cx - rx * 0.58f, cy - ry * 0.56f)
        path.close()
        canvas.drawPath(path, fillPaint)
        fillPaint.shader = null

        drawCircle(canvas, cx, cy, radius * 0.98f, blue, 0.8f, 56)
        drawWaveform(canvas, cx, cy + radius * 1.36f, radius, phase, energy, seaGlass, 27)
    }
}
