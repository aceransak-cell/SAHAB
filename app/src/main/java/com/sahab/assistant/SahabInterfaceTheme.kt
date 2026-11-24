package com.sahab.assistant

import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Applies the selected identity to the complete native home screen, not only its hologram. */
internal object SahabInterfaceTheme {
    private data class Palette(val background:Int,val top:Int,val bottom:Int,val accent:Int,val text:Int,val muted:Int,val border:Int)
    fun apply(root:View,design:SahabHologramView.Design) {
        val p=palette(design); val frame=root as? FrameLayout ?: return
        val scroll=frame.getChildAt(0) as? ScrollView ?: return
        val content=scroll.getChildAt(0) as? LinearLayout ?: return
        if(content.childCount<5 || frame.childCount<2) return
        val brand=content.getChildAt(0) as? TextView
        val subtitle=content.getChildAt(1) as? TextView
        val status=content.getChildAt(2) as? TextView
        val card=content.getChildAt(3) as? LinearLayout
        val tools=content.getChildAt(4) as? LinearLayout
        val transcript=frame.getChildAt(1) as? TextView
        val hint=card?.getChildAt(1) as? TextView
        root.setBackgroundColor(p.background)
        content.background=gradient(content,p.background,p.bottom,28f,p.border)
        brand?.setTextColor(p.accent); subtitle?.setTextColor(p.muted)
        status?.apply { setTextColor(p.text); background=gradient(this,p.top,p.bottom,30f,p.border) }
        card?.background=gradient(card,p.top,p.bottom,30f,p.border)
        hint?.setTextColor(p.muted)
        tools?.let { it.background=gradient(it,p.top,p.bottom,24f,p.border); tint(it,p) }
        transcript?.apply { setTextColor(p.text); background=gradient(this,p.top,p.bottom,22f,p.border) }
    }
    private fun tint(group:ViewGroup,p:Palette) {
        for(i in 0 until group.childCount) when(val child=group.getChildAt(i)) {
            is Button -> { child.setTextColor(p.text); child.background=gradient(child,p.top,p.bottom,15f,p.border) }
            is TextView -> child.setTextColor(p.accent)
            is ViewGroup -> tint(child,p)
        }
    }
    private fun gradient(view:View,top:Int,bottom:Int,radius:Float,stroke:Int)=
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(top,bottom)).apply {
            cornerRadius=radius*view.resources.displayMetrics.density
            setStroke(view.resources.displayMetrics.density.toInt().coerceAtLeast(1),stroke)
        }
    private fun palette(d:SahabHologramView.Design):Palette=when(d) {
        SahabHologramView.Design.NEBULA -> Palette(0xFF0A0614.toInt(),0xFF26162F.toInt(),0xFF120B20.toInt(),0xFFF9A8D4.toInt(),0xFFFEF3C7.toInt(),0xFFC4B5FD.toInt(),0x66F9A8D4)
        SahabHologramView.Design.QUANTUM -> Palette(0xFF020617.toInt(),0xFF151B3B.toInt(),0xFF071827.toInt(),0xFF67D9D0.toInt(),0xFFE2E8F0.toInt(),0xFF9AA9D8.toInt(),0x666366F1)
        SahabHologramView.Design.SILK -> Palette(0xFF1A0F08.toInt(),0xFF3A2415.toInt(),0xFF1A100B.toInt(),0xFFFBBF24.toInt(),0xFFFEF3C7.toInt(),0xFFD6B88B.toInt(),0x66FBBF24)
        SahabHologramView.Design.OBSIDIAN -> Palette(0xFF050505.toInt(),0xFF191D1B.toInt(),0xFF090C0B.toInt(),0xFF10B981.toInt(),0xFFE4E4E7.toInt(),0xFFA1A1AA.toInt(),0x6610B981)
        SahabHologramView.Design.AURORA -> Palette(0xFF020617.toInt(),0xFF10243A.toInt(),0xFF091426.toInt(),0xFF67E8F9.toInt(),0xFFE0E7FF.toInt(),0xFFA78BFA.toInt(),0x66A78BFA)
    }
}
