package com.sahab.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight, offline holographic avatar. Motion is driven by the speech
 * recognizer RMS callback and the assistant's current lifecycle state.
 */
class SahabHologramView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class Mode { IDLE, LISTENING, THINKING, SPEAKING, ERROR }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.3f)
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var mode = Mode.IDLE
    private var inputLevel = 0f
    private var phase = 0f
    private var attached = false

    fun setMode(value: Mode) {
        if (mode != value) {
            mode = value
            invalidate()
        }
    }

    fun setInputLevel(value: Float) {
        inputLevel = value.coerceIn(0f, 1f)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        postInvalidateDelayed(40L)
    }

    override fun onDetachedFromWindow() {
        attached = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(width, height) * 0.31f
        val energy = when (mode) {
            Mode.IDLE -> 0.10f
            Mode.LISTENING -> 0.24f + inputLevel * 0.70f
            Mode.THINKING -> 0.58f
            Mode.SPEAKING -> 0.82f
            Mode.ERROR -> 0.18f
        }
        val primary = if (mode == Mode.ERROR) 0xFFFF7185.toInt() else 0xFF54E7FF.toInt()
        val secondary = if (mode == Mode.ERROR) 0xFFFFA0A8.toInt() else 0xFF9B83FF.toInt()

        glowPaint.shader = RadialGradient(
            cx, cy, radius * (1.65f + energy * 0.22f),
            intArrayOf(0x443BCBFF, 0x183F83D8, 0x003BCBFF),
            floatArrayOf(0f, 0.58f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius * 1.7f, glowPaint)
        glowPaint.shader = null

        ringPaint.color = primary
        ringPaint.alpha = 70
        ringPaint.strokeWidth = dp(1f)
        canvas.drawCircle(cx, cy, radius * (1.48f + 0.025f * sin(phase)), ringPaint)
        ringPaint.alpha = 120
        canvas.save()
        canvas.rotate(phase * 18f, cx, cy)
        val oval = android.graphics.RectF(cx - radius * 1.3f, cy - radius * 0.48f,
            cx + radius * 1.3f, cy + radius * 0.48f)
        canvas.drawOval(oval, ringPaint)
        canvas.restore()

        ringPaint.alpha = 185
        ringPaint.strokeWidth = dp(1.6f)
        canvas.drawCircle(cx, cy, radius * (1.08f + energy * 0.08f), ringPaint)

        val coreRadius = radius * (0.82f + energy * 0.035f)
        corePaint.shader = RadialGradient(
            cx - coreRadius * 0.22f, cy - coreRadius * 0.3f, coreRadius * 1.55f,
            intArrayOf(0xFFB9F7FF.toInt(), 0xFF36BFEA.toInt(), 0xFF5146A8.toInt(), 0xFF101A42.toInt()),
            floatArrayOf(0f, 0.38f, 0.76f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreRadius, corePaint)
        corePaint.shader = null

        ringPaint.color = secondary
        ringPaint.alpha = 210
        ringPaint.strokeWidth = dp(2f)
        canvas.drawCircle(cx, cy, coreRadius * 0.92f, ringPaint)

        // A cloud-like luminous silhouette, drawn as original vector strokes.
        linePaint.color = 0xFFE8FCFF.toInt()
        linePaint.alpha = 230
        linePaint.strokeWidth = dp(3.2f)
        val cloud = android.graphics.Path().apply {
            moveTo(cx - radius * 0.42f, cy + radius * 0.12f)
            cubicTo(cx - radius * 0.62f, cy - radius * 0.04f,
                cx - radius * 0.48f, cy - radius * 0.34f,
                cx - radius * 0.22f, cy - radius * 0.27f)
            cubicTo(cx - radius * 0.08f, cy - radius * 0.62f,
                cx + radius * 0.42f, cy - radius * 0.48f,
                cx + radius * 0.43f, cy - radius * 0.13f)
            cubicTo(cx + radius * 0.76f, cy - radius * 0.12f,
                cx + radius * 0.76f, cy + radius * 0.29f,
                cx + radius * 0.38f, cy + radius * 0.31f)
            lineTo(cx - radius * 0.30f, cy + radius * 0.31f)
            cubicTo(cx - radius * 0.52f, cy + radius * 0.31f,
                cx - radius * 0.58f, cy + radius * 0.20f,
                cx - radius * 0.42f, cy + radius * 0.12f)
        }
        canvas.drawPath(cloud, linePaint)

        // Orbiting light points create a restrained holographic depth effect.
        for (index in 0 until 5) {
            val angle = phase + index * (2f * PI.toFloat() / 5f)
            val orbit = radius * (1.27f + (index % 2) * 0.10f)
            dotPaint.color = if (index % 2 == 0) primary else secondary
            dotPaint.alpha = 150 + (energy * 100f).toInt()
            canvas.drawCircle(
                cx + cos(angle) * orbit,
                cy + sin(angle) * orbit * 0.48f,
                dp(2.1f + energy * 1.4f),
                dotPaint
            )
        }

        // A compact voice waveform reacts to the real recognizer input level.
        val bars = 25
        val totalWidth = radius * 1.48f
        val startX = cx - totalWidth / 2f
        for (i in 0 until bars) {
            val normalized = i / (bars - 1f)
            val envelope = 0.22f + 0.78f * sin(normalized * PI.toFloat()).toFloat()
            val ripple = 0.25f + 0.75f * kotlin.math.abs(sin(phase * 2f + i * 0.62f))
            val heightFactor = (0.10f + energy * envelope * ripple).coerceAtMost(0.95f)
            val x = startX + normalized * totalWidth
            linePaint.color = primary
            linePaint.alpha = 180
            linePaint.strokeWidth = dp(2f)
            val half = dp(2f) + radius * 0.10f * heightFactor
            canvas.drawLine(x, cy + radius * 0.66f - half, x, cy + radius * 0.66f + half, linePaint)
        }

        val phaseStep = when (mode) {
            Mode.IDLE -> 0.008f
            Mode.LISTENING -> 0.025f + inputLevel * 0.045f
            Mode.THINKING -> 0.052f
            Mode.SPEAKING -> 0.065f
            Mode.ERROR -> 0.012f
        }
        phase = (phase + phaseStep) % (2f * PI.toFloat())
        if (attached) postInvalidateDelayed(40L)
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
