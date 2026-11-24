package com.sahab.assistant

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout

/** Stable host for five premium renderers; voice capture and command execution stay independent. */
class SahabHologramView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : FrameLayout(context, attrs) {
    enum class Mode { IDLE, LISTENING, THINKING, SPEAKING, ERROR }
    enum class Design(val key: String, val spokenName: String) {
        NEBULA("nebula","زهرة السديم"),
        QUANTUM("quantum","الشبكة الكمية"),
        SILK("silk","الدوامة الحريرية"),
        OBSIDIAN("obsidian","صدى السبج"),
        AURORA("aurora","منشور الشفق");
        companion object {
            fun fromKey(value: String?): Design = values().firstOrNull { it.key == value?.trim()?.lowercase() } ?: NEBULA
        }
    }
    companion object { const val PREFS_KEY = "hologram_design" }
    private var activeDesign=Design.NEBULA
    private var activeRenderer: SahabAnimatedHologramView?=null
    private var currentMode=Mode.IDLE
    private var currentInputLevel=0f
    init { clipChildren=false; clipToPadding=false; importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES; setDesign(Design.NEBULA) }
    fun setMode(value: Mode) { currentMode=value; activeRenderer?.updateMode(value) }
    fun setInputLevel(value: Float) { currentInputLevel=value.coerceIn(0f,1f); activeRenderer?.updateInputLevel(currentInputLevel) }
    fun setDesign(value: Design) {
        if(activeDesign==value && activeRenderer!=null) return
        activeDesign=value
        val renderer=when(value) {
            Design.NEBULA -> SahabNebulaBloomView(context)
            Design.QUANTUM -> SahabQuantumLatticeView(context)
            Design.SILK -> SahabSilkVortexView(context)
            Design.OBSIDIAN -> SahabObsidianEchoView(context)
            Design.AURORA -> SahabAuroraPrismView(context)
        }
        renderer.updateMode(currentMode); renderer.updateInputLevel(currentInputLevel)
        renderer.contentDescription="سحاب، "+value.spokenName
        activeRenderer=renderer; removeAllViews()
        addView(renderer,LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT))
    }
    fun setDesign(key: String?) { setDesign(Design.fromKey(key)) }
    fun currentDesignKey(): String = activeDesign.key
}
