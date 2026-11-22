package com.sahab.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/** Brilliant-cut floating diamond with pearl, platinum and muted blue refractions. */
internal class SahabHolographicDiamondView(context: Context) : SahabAnimatedHologramView(context) {
    private val pearl = 0xFFE1E6DF.toInt()
    private val champagne = 0xFFB9B39A.toInt()
    private val glacial = 0xFF8EC7C9.toInt()
    private val platinum = 0xFFB7C7CA.toInt()
    private val navy = 0xFF1A3A4B.toInt()

    override fun drawDesign(canvas: Canvas, cx: Float, cy: Float, radius: Float, phase: Float, energy: Float) {
        val floatOffset = sin(phase * 0.72f) * radius * 0.035f
        val y = cy + floatOffset
        val halfWidth = radius * 1.12f
        val tableY = y - radius * 0.40f
        val girdleY = y + radius * 0.05f
        val pointY = y + radius * 1.16f

        drawGlow(canvas, cx, y, radius * 2.1f, glacial, 25 + (energy * 22).toInt())
        drawRotatedOval(canvas, cx, y + radius * 0.16f, radius * 1.45f, radius * 0.42f,
            -10f + phase * 5f, platinum, 0.85f, 68)
        drawCircle(canvas, cx, y + radius * 1.38f, radius * 0.88f, glacial, 0.9f, 38)

        // Crown: a broad, sharply cut top with a small table facet.
        drawPolygon(canvas, arrayOf(
            p(cx - halfWidth, girdleY),
            p(cx - radius * 0.68f, tableY),
            p(cx - radius * 0.32f, y - radius * 0.52f),
            p(cx + radius * 0.32f, y - radius * 0.52f),
            p(cx + radius * 0.68f, tableY),
            p(cx + halfWidth, girdleY)
        ), intArrayOf(0xDCEAF2EE.toInt(), 0xB9A8D4D2.toInt(), 0xD8E2E9DF.toInt(), 0xB98EBCC0.toInt()))

        // Pavilion: long triangular facets converge at a clean lower point.
        drawPolygon(canvas, arrayOf(
            p(cx - halfWidth, girdleY),
            p(cx - radius * 0.52f, y + radius * 0.48f),
            p(cx, pointY),
            p(cx + radius * 0.52f, y + radius * 0.48f),
            p(cx + halfWidth, girdleY)
        ), intArrayOf(0xB94C8994.toInt(), 0xD9E1EAE2.toInt(), 0xB96EA7AA.toInt(), 0xD8B7C6BE.toInt()))

        // Individual facets create a real cut-stone read instead of a simple diamond icon.
        drawPolygon(canvas, arrayOf(
            p(cx - radius * 0.68f, tableY), p(cx - radius * 0.32f, y - radius * 0.52f),
            p(cx, girdleY), p(cx - radius * 0.52f, y + radius * 0.48f),
            p(cx - halfWidth, girdleY)
        ), intArrayOf(0xA9D5E5E0.toInt(), 0xB9F0F2E8.toInt(), 0xA95C9AA3.toInt(), 0xC9A9C9C6.toInt()))
        drawPolygon(canvas, arrayOf(
            p(cx + radius * 0.68f, tableY), p(cx + radius * 0.32f, y - radius * 0.52f),
            p(cx, girdleY), p(cx + radius * 0.52f, y + radius * 0.48f),
            p(cx + halfWidth, girdleY)
        ), intArrayOf(0xC9E8EDE3.toInt(), 0xA98DB8BE.toInt(), 0xB9C5D9D3.toInt(), 0xA958929D.toInt()))

        // Crisp edges and girdle line catch light only at selected angles.
        drawLine(canvas, cx - halfWidth, girdleY, cx, pointY, platinum, 0.9f, 132)
        drawLine(canvas, cx + halfWidth, girdleY, cx, pointY, platinum, 0.9f, 132)
        drawLine(canvas, cx - radius * 0.68f, tableY, cx + radius * 0.68f, tableY, pearl, 0.85f, 145)
        drawLine(canvas, cx - halfWidth, girdleY, cx + halfWidth, girdleY, champagne, 1.0f, 125)
        drawLine(canvas, cx, y - radius * 0.52f, cx, pointY, pearl, 0.8f, 95)

        // A restrained moving caustic travels across the top facets.
        val glintX = cx + cos(phase * 0.65f) * radius * 0.56f
        drawLine(canvas, glintX - radius * 0.15f, y - radius * 0.30f,
            glintX + radius * 0.12f, y - radius * 0.08f, pearl, 1.3f, 90)

        // The levitation halo is a fine ellipse, not a bright platform.
        drawRotatedOval(canvas, cx, y + radius * 1.48f, radius * 0.76f, radius * 0.15f,
            0f, champagne, 0.9f, 75)
        drawWaveform(canvas, cx, y + radius * 1.70f, radius, phase, energy, glacial, 23)
    }

    private fun p(x: Float, y: Float): FloatArray = floatArrayOf(x, y)

    private fun drawPolygon(canvas: Canvas, points: Array<FloatArray>, colors: IntArray) {
        path.reset()
        path.moveTo(points[0][0], points[0][1])
        for (index in 1 until points.size) path.lineTo(points[index][0], points[index][1])
        path.close()
        fillPaint.shader = LinearGradient(
            points[0][0], points[0][1], points[points.size / 2][0], points[points.size / 2][1],
            colors[0], colors[2], Shader.TileMode.CLAMP
        )
        fillPaint.alpha = 220
        canvas.drawPath(path, fillPaint)
        fillPaint.shader = null
        strokePaint.color = colors[1]
        strokePaint.alpha = 100
        strokePaint.strokeWidth = dp(0.75f)
        canvas.drawPath(path, strokePaint)
    }
}
