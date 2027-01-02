package com.sahab.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

/**
 * Shared low-allocation animation surface for Sahab's five independent visual identities.
 * Each concrete view owns its geometry; this class owns timing, voice energy and shared drawing tools.
 */
internal abstract class SahabAnimatedHologramView(context: Context) : View(context) {
    protected val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    protected val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val path = Path()
    protected val rect = RectF()

    protected var phase = 0f
        private set
    protected var energy = 0.12f
        private set
    protected var inputLevel = 0f
        private set
    private var rawInputLevel = 0f
    private var peakLevel = 0f
    protected var mode = SahabHologramView.Mode.IDLE
        private set

    private var attached = false
    private var frameQueued = false

    init {
        contentDescription = "Sahab animated holographic visualizer"
    }

    fun updateMode(value: SahabHologramView.Mode) {
        if (mode != value) {
            mode = value
            scheduleFrame()
        }
    }

    fun updateInputLevel(value: Float) {
        rawInputLevel = value.coerceIn(0f, 1f)
        if (mode == SahabHologramView.Mode.LISTENING) scheduleFrame()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        scheduleFrame()
    }

    override fun onDetachedFromWindow() {
        attached = false
        frameQueued = false
        removeCallbacks(frameRunnable)
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE && isShown) scheduleFrame()
        else {
            frameQueued = false
            removeCallbacks(frameRunnable)
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE && isShown) scheduleFrame()
        else {
            frameQueued = false
            removeCallbacks(frameRunnable)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val cx = width * 0.5f
        val cy = height * 0.48f
        val radius = minOf(width, height) * 0.245f
        // Fast attack and slower release make the visualizer feel connected to speech
        // without jittering at the recognizer's comparatively low callback rate.
        val attack = 0.42f
        val release = 0.16f
        inputLevel += (rawInputLevel - inputLevel) *
            if (rawInputLevel > inputLevel) attack else release
        peakLevel = if (inputLevel >= peakLevel) inputLevel
            else (peakLevel - 0.018f).coerceAtLeast(inputLevel)

        val targetEnergy = when (mode) {
            SahabHologramView.Mode.IDLE -> 0.13f
            SahabHologramView.Mode.LISTENING -> 0.20f + inputLevel * 0.66f
            SahabHologramView.Mode.THINKING -> 0.56f
            SahabHologramView.Mode.SPEAKING -> 0.72f
            SahabHologramView.Mode.ERROR -> 0.24f
        }
        energy += (targetEnergy - energy) * 0.20f

        val backgroundTint = when (mode) {
            SahabHologramView.Mode.ERROR -> 0xFF6C3542.toInt()
            else -> 0xFF173B49.toInt()
        }
        drawGlow(canvas, cx, cy, radius * 2.45f, backgroundTint, 24)
        drawDesign(canvas, cx, cy, radius, phase, energy)

        val speed = when (mode) {
            SahabHologramView.Mode.IDLE -> 0.010f
            SahabHologramView.Mode.LISTENING -> 0.014f + inputLevel * 0.020f
            SahabHologramView.Mode.THINKING -> 0.026f
            SahabHologramView.Mode.SPEAKING -> 0.032f
            SahabHologramView.Mode.ERROR -> 0.008f
        }
        phase = (phase + speed) % (2f * PI.toFloat())
        scheduleFrame()
    }

    protected abstract fun drawDesign(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        phase: Float,
        energy: Float
    )

    protected fun drawGlow(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int,
        alpha: Int
    ) {
        glowPaint.shader = RadialGradient(
            cx, cy, radius,
            intArrayOf(withAlpha(color, alpha), withAlpha(color, alpha / 3), Color.TRANSPARENT),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, glowPaint)
        glowPaint.shader = null
    }

    protected fun drawGradientDisc(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        colors: IntArray,
        positions: FloatArray? = null
    ) {
        fillPaint.shader = RadialGradient(
            cx - radius * 0.24f,
            cy - radius * 0.30f,
            radius * 1.55f,
            colors,
            positions,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, fillPaint)
        fillPaint.shader = null
    }

    protected fun drawCircle(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int,
        width: Float,
        alpha: Int = 255
    ) {
        strokePaint.color = color
        strokePaint.alpha = alpha
        strokePaint.strokeWidth = dp(width)
        canvas.drawCircle(cx, cy, radius, strokePaint)
    }

    protected fun drawLine(
        canvas: Canvas,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        color: Int,
        width: Float,
        alpha: Int = 255
    ) {
        strokePaint.color = color
        strokePaint.alpha = alpha
        strokePaint.strokeWidth = dp(width)
        canvas.drawLine(x1, y1, x2, y2, strokePaint)
    }

    protected fun drawDot(
        canvas: Canvas,
        x: Float,
        y: Float,
        radius: Float,
        color: Int,
        alpha: Int = 220
    ) {
        detailPaint.color = color
        detailPaint.alpha = alpha
        canvas.drawCircle(x, y, dp(radius), detailPaint)
    }

    protected fun drawRotatedOval(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radiusX: Float,
        radiusY: Float,
        rotation: Float,
        color: Int,
        width: Float,
        alpha: Int
    ) {
        rect.set(cx - radiusX, cy - radiusY, cx + radiusX, cy + radiusY)
        strokePaint.color = color
        strokePaint.alpha = alpha
        strokePaint.strokeWidth = dp(width)
        canvas.save()
        canvas.rotate(rotation, cx, cy)
        canvas.drawOval(rect, strokePaint)
        canvas.restore()
    }

    protected fun drawWaveform(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        phase: Float,
        energy: Float,
        color: Int,
        bars: Int = 31
    ) {
        val totalWidth = radius * 1.72f
        val signal = when (mode) {
            SahabHologramView.Mode.LISTENING -> inputLevel
            SahabHologramView.Mode.SPEAKING -> 0.76f
            SahabHologramView.Mode.THINKING -> 0.24f
            SahabHologramView.Mode.ERROR -> 0.035f
            SahabHologramView.Mode.IDLE -> 0.055f
        }
        val response = (signal * 0.78f + energy * 0.22f).coerceIn(0f, 1f)
        for (index in 0 until bars) {
            val t = index / (bars - 1f)
            val envelope = 0.16f + 0.84f * sin(t * PI).toFloat()
            // Layered harmonics create a spectrum-like visual response. These are
            // visual harmonics driven by RMS amplitude, not measured frequency bins.
            val low = kotlin.math.abs(sin(phase * 1.25f + index * 0.19f))
            val mid = kotlin.math.abs(sin(phase * 1.9f + index * 0.47f + 0.8f))
            val high = kotlin.math.abs(sin(phase * 2.8f + index * 0.83f + 1.7f))
            val harmonic = low * 0.48f + mid * 0.34f + high * 0.18f
            val height = dp(1.5f) + radius * 0.19f * envelope *
                (0.10f + response * 0.90f) * (0.22f + harmonic * 0.78f)
            val x = cx - totalWidth / 2f + totalWidth * t
            val alpha = (58f + response * 172f).toInt().coerceIn(0, 230)
            drawLine(canvas, x, cy - height, x, cy + height, color, 1.25f, alpha)
        }

        if (mode == SahabHologramView.Mode.LISTENING && peakLevel > 0.08f) {
            val peakHeight = radius * 0.19f * peakLevel
            drawLine(
                canvas, cx - dp(5f), cy - peakHeight, cx + dp(5f), cy - peakHeight,
                color, 1.6f, (90f + peakLevel * 150f).toInt()
            )
        }
    }

    protected fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    protected fun dp(value: Float): Float = value * resources.displayMetrics.density

    private val frameRunnable = Runnable {
        frameQueued = false
        if (attached && isShown && windowVisibility == VISIBLE) invalidate()
    }

    private fun scheduleFrame() {
        if (!attached || !isShown || windowVisibility != VISIBLE || frameQueued) return
        frameQueued = true
        postDelayed(frameRunnable, 40L)
    }
}
