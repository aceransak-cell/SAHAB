package com.sahab.assistant

import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Keeps the complete home surface in the same graphite / smoked-glass identity. */
internal object SahabInterfaceTheme {
    private data class Palette(
        val background: Int, val top: Int, val bottom: Int,
        val accent: Int, val text: Int, val muted: Int, val border: Int
    )

    fun apply(root: View, design: SahabHologramView.Design) {
        val p = palette(design)
        val frame = root as? FrameLayout ?: return
        val scroll = frame.getChildAt(0) as? ScrollView ?: return
        val content = scroll.getChildAt(0) as? LinearLayout ?: return
        if (content.childCount < 5 || frame.childCount < 2) return
        val topLine = content.getChildAt(0) as? ViewGroup
        val brand = topLine?.getChildAt(0) as? TextView
        val edition = topLine?.getChildAt(1) as? TextView
        val subtitle = content.getChildAt(1) as? TextView
        val status = content.getChildAt(2) as? TextView
        val card = content.getChildAt(3) as? LinearLayout
        val hologramHint = card?.getChildAt(1) as? TextView
        val tools = content.getChildAt(4) as? LinearLayout
        val transcript = frame.getChildAt(1) as? TextView

        root.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(p.background, 0xFF12171D.toInt(), 0xFF080A0D.toInt())
        )
        content.background = glass(content, p.top, p.bottom, 28f, p.border)
        brand?.apply {
            setTextColor(p.text)
            setShadowLayer(10f, 0f, 2f, (p.accent and 0x00FFFFFF) or 0x44000000)
        }
        edition?.apply {
            setTextColor(p.accent)
            background = glass(this, p.top, p.bottom, 18f, p.border)
        }
        subtitle?.setTextColor(p.muted)
        status?.apply {
            setTextColor(p.accent)
            background = glass(this, p.top, p.bottom, 30f, p.border)
            setShadowLayer(8f, 0f, 0f, p.border)
        }
        card?.apply {
            background = glass(this, p.top, p.bottom, 30f, p.border)
            elevation = 10f * resources.displayMetrics.density
        }
        hologramHint?.setTextColor(p.muted)
        tools?.let {
            it.background = glass(it, p.top, p.bottom, 25f, p.border)
            tint(it, p)
        }
        transcript?.apply {
            setTextColor(p.text)
            background = glass(this, p.top, p.bottom, 22f, p.border)
        }
    }

    private fun tint(group: ViewGroup, p: Palette) {
        for (index in 0 until group.childCount) {
            when (val child = group.getChildAt(index)) {
                is Button -> {
                    child.setTextColor(p.text)
                    child.background = glass(child, p.top, p.bottom, 16f, p.border)
                }
                is TextView -> child.setTextColor(p.accent)
                is ViewGroup -> tint(child, p)
            }
        }
    }

    private fun glass(view: View, top: Int, bottom: Int, radius: Float, stroke: Int) =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(top, 0xDD20262D.toInt(), bottom)
        ).apply {
            cornerRadius = radius * view.resources.displayMetrics.density
            setStroke(view.resources.displayMetrics.density.toInt().coerceAtLeast(1), stroke)
        }

    private fun palette(design: SahabHologramView.Design): Palette {
        val accent = when (design) {
            SahabHologramView.Design.NEBULA -> 0xFFC9B9D8.toInt()
            SahabHologramView.Design.QUANTUM -> 0xFF9ED9E5.toInt()
            SahabHologramView.Design.SILK -> 0xFFD8C39C.toInt()
            SahabHologramView.Design.OBSIDIAN -> 0xFFB7C7C2.toInt()
            SahabHologramView.Design.AURORA -> 0xFFB7DCE5.toInt()
        }
        return Palette(
            background = 0xFF080A0D.toInt(),
            top = 0xE52A3037.toInt(),
            bottom = 0xE50D1116.toInt(),
            accent = accent,
            text = SahabGlassUi.TEXT,
            muted = SahabGlassUi.TEXT_SECONDARY,
            border = 0x66D9E0E6
        )
    }
}
