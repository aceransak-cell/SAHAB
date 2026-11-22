package com.sahab.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/** Faceted translucent reactor crystal with restrained metallic orbital geometry. */
internal class SahabCrystalCoreView(context: Context) : SahabAnimatedHologramView(context) {
    private val ice = 0xFFBCE9E8.toInt()
    private val aqua = 0xFF73C9C8.toInt()
    private val teal = 0xFF3B8F96.toInt()
    private val silver = 0xFFC2D0D2.toInt()
    private val deep = 0xFF163B4B.toInt()

    override fun drawDesign(canvas: Canvas, cx: Float, cy: Float, radius: Float, phase: Float, energy: Float) {
        val pulse = 1f + 0.018f * sin(phase * 1.4f) * (0.35f + energy)
        val r = radius * pulse

        drawGlow(canvas, cx, cy, r * 1.75f, aqua, 34 + (energy * 18).toInt())
        drawRotatedOval(canvas, cx, cy, r * 1.60f, r * 0.58f, -24f + phase * 7f, silver, 0.85f, 88)
        drawRotatedOval(canvas, cx, cy, r * 1.48f, r * 0.49f, 63f - phase * 5f, aqua, 1.0f, 105)
        drawCircle(canvas, cx, cy, r * 1.28f, deep, 0.8f, 78)

        // Outer crystal silhouette: deliberately angular, not spherical.
        val top = cy - r * 1.02f
        val upperLeftX = cx - r * 0.72f
        val upperRightX = cx + r * 0.72f
        val shoulderY = cy - r * 0.43f
        val sideY = cy + r * 0.12f
        val bottom = cy + r * 1.02f
        val left = cx - r * 0.92f
        val right = cx + r * 0.92f

        drawFacet(canvas, intArrayOf(
            px(cx, top), px(upperLeftX, shoulderY), px(cx, cy), px(upperRightX, shoulderY)
        ), intArrayOf(0xD9D8FFFF.toInt(), 0xB95DAFBF.toInt(), 0xB93A7F8D.toInt(), 0xE5E8FFFF.toInt()))
        drawFacet(canvas, intArrayOf(
            px(upperLeftX, shoulderY), px(left, sideY), px(cx - r * 0.42f, bottom * 0.0f + cy + r * 0.56f), px(cx, cy)
        ), intArrayOf(0xA94C9BAA.toInt(), 0xC7D2F4F1.toInt(), 0xB83A7C89.toInt(), 0xD9B7E9E8.toInt()))
        drawFacet(canvas, intArrayOf(
            px(upperRightX, shoulderY), px(cx, cy), px(cx + r * 0.42f, cy + r * 0.56f), px(right, sideY)
        ), intArrayOf(0xD8E4FFFF.toInt(), 0xB76AAEB6.toInt(), 0xB43B7885.toInt(), 0xC7C5E1DF.toInt()))
        drawFacet(canvas, intArrayOf(
            px(left, sideY), px(cx, cy), px(cx, bottom), px(cx - r * 0.42f, cy + r * 0.56f)
        ), intArrayOf(0xA92C6574.toInt(), 0xB9A7D9D8.toInt(), 0xD9E5F5F2.toInt(), 0xB84B9098.toInt()))
        drawFacet(canvas, intArrayOf(
            px(cx, cy), px(right, sideY), px(cx + r * 0.42f, cy + r * 0.56f), px(cx, bottom)
        ), intArrayOf(0xC7C6F1ED.toInt(), 0xA93E7884.toInt(), 0xB9E2F2EE.toInt(), 0xD9A8D7D7.toInt()))

        // Precision edge highlights and internal light spine.
        drawLine(canvas, cx, top, left, sideY, ice, 1.0f, 190)
        drawLine(canvas, cx, top, right, sideY, ice, 1.0f, 190)
        drawLine(canvas, left, sideY, cx, bottom, silver, 0.8f, 155)
        drawLine(canvas, right, sideY, cx, bottom, silver, 0.8f, 155)
        drawLine(canvas, cx, top + r * 0.18f, cx, bottom - r * 0.08f, ice, 1.2f, 145)
        drawGlow(canvas, cx, cy - r * 0.06f, r * 0.72f, ice, 32 + (energy * 28).toInt())

        drawGradientDisc(
            canvas, cx, cy - r * 0.02f, r * 0.25f,
            intArrayOf(0xFFE7FFFF.toInt(), 0xA8A5E8E7.toInt(), 0x003A9CA7)
        )
        drawWaveform(canvas, cx, cy + r * 1.34f, r, phase, energy, aqua, 27)

        val orbitAngle = phase * 0.7f
        drawDot(canvas, cx + cos(orbitAngle) * r * 1.58f, cy + sin(orbitAngle) * r * 0.56f,
            2.0f, ice, 185)
    }

    private fun px(x: Float, y: Float): IntArray = intArrayOf(x.toInt(), y.toInt())

    private fun drawFacet(canvas: Canvas, points: Array<IntArray>, colors: IntArray) {
        path.reset()
        path.moveTo(points[0][0].toFloat(), points[0][1].toFloat())
        for (index in 1 until points.size) path.lineTo(points[index][0].toFloat(), points[index][1].toFloat())
        path.close()
        fillPaint.shader = LinearGradient(
            points[0][0].toFloat(), points[0][1].toFloat(),
            points[2][0].toFloat(), points[2][1].toFloat(),
            colors[0], colors[2], Shader.TileMode.CLAMP
        )
        fillPaint.alpha = 220
        canvas.drawPath(path, fillPaint)
        fillPaint.shader = null
        strokePaint.color = colors[1]
        strokePaint.alpha = 115
        strokePaint.strokeWidth = dp(0.75f)
        canvas.drawPath(path, strokePaint)
    }
}
