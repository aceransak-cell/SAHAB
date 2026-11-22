package com.sahab.assistant

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout

/**
 * Stable host API retained for the existing screen and voice-state controller.
 * It swaps only the active visual renderer; service state and audio routing stay untouched.
 */
class SahabHologramView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    enum class Mode { IDLE, LISTENING, THINKING, SPEAKING, ERROR }

    enum class Design(val key: String, val spokenName: String) {
        CRYSTAL("crystal", "النواة البلورية"),
        NEURAL("neural", "الموجة العصبية"),
        PLASMA("plasma", "البلازما السائلة"),
        EYE("eye", "العين الرقمية"),
        DIAMOND("diamond", "الماسة الهولوغرافية");

        companion object {
            fun fromKey(value: String?): Design =
                values().firstOrNull { it.key == value?.trim()?.lowercase() } ?: CRYSTAL
        }
    }

    companion object {
        const val PREFS_KEY = "hologram_design"
    }

    private var activeDesign = Design.CRYSTAL
    private var activeRenderer: SahabAnimatedHologramView? = null
    private var currentMode = Mode.IDLE
    private var currentInputLevel = 0f

    init {
        clipChildren = false
        clipToPadding = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        setDesign(Design.CRYSTAL)
    }

    fun setMode(value: Mode) {
        currentMode = value
        activeRenderer?.updateMode(value)
    }

    fun setInputLevel(value: Float) {
        currentInputLevel = value.coerceIn(0f, 1f)
        activeRenderer?.updateInputLevel(currentInputLevel)
    }

    fun setDesign(value: Design) {
        if (activeDesign == value && activeRenderer != null) return
        activeDesign = value
        val renderer = when (value) {
            Design.CRYSTAL -> SahabCrystalCoreView(context)
            Design.NEURAL -> SahabNeuralWaveView(context)
            Design.PLASMA -> SahabLiquidPlasmaView(context)
            Design.EYE -> SahabDigitalEyeView(context)
            Design.DIAMOND -> SahabHolographicDiamondView(context)
        }
        renderer.updateMode(currentMode)
        renderer.updateInputLevel(currentInputLevel)
        renderer.contentDescription = "سحاب، ${value.spokenName}"
        activeRenderer = renderer
        removeAllViews()
        addView(
            renderer,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }

    fun setDesign(key: String?) {
        setDesign(Design.fromKey(key))
    }

    fun currentDesignKey(): String = activeDesign.key
}
