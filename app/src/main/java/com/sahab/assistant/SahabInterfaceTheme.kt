package com.sahab.assistant

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Complete light/dark/system appearance for the SAHAB home cockpit. */
internal object SahabInterfaceTheme {
    const val PREFS = "sahab_interface_appearance"
    const val MODE_KEY = "appearance_mode"

    enum class Mode(val key: String, val label: String) {
        SYSTEM("system", "تلقائي"),
        DARK("dark", "داكن"),
        LIGHT("light", "فاتح");

        companion object {
            fun fromKey(value: String?): Mode =
                values().firstOrNull { it.key == value } ?: SYSTEM
        }
    }

    private data class Palette(
        val background: Int, val backgroundMid: Int, val backgroundBottom: Int,
        val top: Int, val middle: Int, val bottom: Int,
        val accent: Int, val text: Int, val muted: Int, val border: Int,
        val buttonText: Int, val isLight: Boolean
    )

    fun currentMode(activity: Activity): Mode =
        Mode.fromKey(activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE)
            .getString(MODE_KEY, Mode.SYSTEM.key))

    fun isLight(activity: Activity): Boolean = when (currentMode(activity)) {
        Mode.DARK -> false
        Mode.LIGHT -> true
        Mode.SYSTEM -> (activity.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    fun cycle(activity: Activity): Mode {
        val next = when (currentMode(activity)) {
            Mode.SYSTEM -> Mode.DARK
            Mode.DARK -> Mode.LIGHT
            Mode.LIGHT -> Mode.SYSTEM
        }
        activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE)
            .edit().putString(MODE_KEY, next.key).apply()
        return next
    }

    fun apply(root: View, design: SahabHologramView.Design) {
        val activity = root.context as? Activity ?: return
        val mode = currentMode(activity)
        val light = when (mode) {
            Mode.DARK -> false
            Mode.LIGHT -> true
            Mode.SYSTEM -> (activity.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        val p = palette(design, light)
        val frame = root as? FrameLayout ?: return
        val scroll = frame.getChildAt(0) as? ScrollView ?: return
        val content = scroll.getChildAt(0) as? LinearLayout ?: return
        if (content.childCount < 5 || frame.childCount < 2) return
        val topLine = content.getChildAt(0) as? ViewGroup
        val brand = topLine?.getChildAt(0) as? TextView
        val edition = topLine?.getChildAt(1) as? TextView
        val modeButton = topLine?.getChildAt(2) as? Button
        val subtitle = content.getChildAt(1) as? TextView
        val status = content.getChildAt(2) as? TextView
        val card = content.getChildAt(3) as? LinearLayout
        val hologramHint = card?.getChildAt(1) as? TextView
        val tools = content.getChildAt(4) as? LinearLayout
        val transcript = frame.getChildAt(1) as? TextView

        root.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(p.background, p.backgroundMid, p.backgroundBottom)
        )
        content.background = glass(content, p.top, p.middle, p.bottom, 28f, p.border)
        brand?.apply {
            setTextColor(p.text)
            setShadowLayer(if (light) 4f else 10f, 0f, 2f, withAlpha(p.accent, if (light) 35 else 68))
        }
        edition?.apply {
            setTextColor(p.accent)
            background = glass(this, p.top, p.middle, p.bottom, 18f, p.border)
        }
        modeButton?.apply {
            text = "المظهر: ${mode.label}"
            setTextColor(p.text)
            background = glass(this, p.top, p.middle, p.bottom, 16f, p.border)
            contentDescription = "تغيير مظهر سحاب. الوضع الحالي ${mode.label}"
        }
        subtitle?.setTextColor(p.muted)
        status?.apply {
            setTextColor(p.accent)
            background = glass(this, p.top, p.middle, p.bottom, 30f, p.border)
            setShadowLayer(if (light) 2f else 8f, 0f, 0f, withAlpha(p.border, 100))
        }
        card?.apply {
            background = glass(this, p.top, p.middle, p.bottom, 30f, p.border)
            elevation = 10f * resources.displayMetrics.density
        }
        hologramHint?.setTextColor(p.muted)
        tools?.let {
            it.background = glass(it, p.top, p.middle, p.bottom, 25f, p.border)
            tint(it, p)
        }
        transcript?.apply {
            setTextColor(p.text)
            background = glass(this, p.top, p.middle, p.bottom, 22f, p.border)
        }
        applySystemBars(activity, light)
    }

    private fun tint(group: ViewGroup, p: Palette) {
        for (index in 0 until group.childCount) {
            when (val child = group.getChildAt(index)) {
                is Button -> {
                    child.setTextColor(p.buttonText)
                    child.background = glass(child, p.top, p.middle, p.bottom, 16f, p.border)
                }
                is EditText -> {
                    child.setTextColor(p.text)
                    child.setHintTextColor(p.muted)
                    child.background = glass(child, p.top, p.middle, p.bottom, 15f, p.border)
                }
                is TextView -> child.setTextColor(p.accent)
                is ViewGroup -> {
                    child.background = glass(child, p.top, p.middle, p.bottom, 18f, withAlpha(p.border, 150))
                    tint(child, p)
                }
            }
        }
    }

    private fun glass(
        view: View, top: Int, middle: Int, bottom: Int, radius: Float, stroke: Int
    ) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(top, middle, bottom)
    ).apply {
        cornerRadius = radius * view.resources.displayMetrics.density
        setStroke(view.resources.displayMetrics.density.toInt().coerceAtLeast(1), stroke)
    }

    private fun applySystemBars(activity: Activity, light: Boolean) {
        val window = activity.window
        val bar = if (light) 0xFFE7EAED.toInt() else 0xFF080A0D.toInt()
        window.statusBarColor = bar
        window.navigationBarColor = bar
        var flags = window.decorView.systemUiVisibility
        val lightStatus = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        val lightNavigation = if (android.os.Build.VERSION.SDK_INT >= 26)
            View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
        flags = if (light) flags or lightStatus or lightNavigation
            else flags and lightStatus.inv() and lightNavigation.inv()
        window.decorView.systemUiVisibility = flags
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    private fun palette(design: SahabHologramView.Design, light: Boolean): Palette {
        val darkAccent = when (design) {
            SahabHologramView.Design.NEBULA -> 0xFFC9B9D8.toInt()
            SahabHologramView.Design.QUANTUM -> 0xFF9ED9E5.toInt()
            SahabHologramView.Design.SILK -> 0xFFD8C39C.toInt()
            SahabHologramView.Design.OBSIDIAN -> 0xFFB7C7C2.toInt()
            SahabHologramView.Design.AURORA -> 0xFFB7DCE5.toInt()
        }
        val lightAccent = when (design) {
            SahabHologramView.Design.NEBULA -> 0xFF755C91.toInt()
            SahabHologramView.Design.QUANTUM -> 0xFF287B8D.toInt()
            SahabHologramView.Design.SILK -> 0xFF8A6A32.toInt()
            SahabHologramView.Design.OBSIDIAN -> 0xFF526D65.toInt()
            SahabHologramView.Design.AURORA -> 0xFF397B91.toInt()
        }
        return if (light) Palette(
            background = 0xFFE7EAED.toInt(),
            backgroundMid = 0xFFF4F5F6.toInt(),
            backgroundBottom = 0xFFDDE2E6.toInt(),
            top = 0xDFFFFFFF.toInt(),
            middle = 0xEAFBFCFD.toInt(),
            bottom = 0xDCE5E9ED.toInt(),
            accent = lightAccent,
            text = 0xFF202830.toInt(),
            muted = 0xFF596671.toInt(),
            border = 0x88798590.toInt(),
            buttonText = 0xFF26313A.toInt(),
            isLight = true
        ) else Palette(
            background = 0xFF080A0D.toInt(),
            backgroundMid = 0xFF12171D.toInt(),
            backgroundBottom = 0xFF080A0D.toInt(),
            top = 0xE52A3037.toInt(),
            middle = 0xDD20262D.toInt(),
            bottom = 0xE50D1116.toInt(),
            accent = darkAccent,
            text = SahabGlassUi.TEXT,
            muted = SahabGlassUi.TEXT_SECONDARY,
            border = 0x66D9E0E6,
            buttonText = SahabGlassUi.TEXT,
            isLight = false
        )
    }
}
