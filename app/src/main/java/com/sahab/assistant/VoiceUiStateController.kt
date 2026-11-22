package com.sahab.assistant

import android.app.Activity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Renders persisted voice-service state into the main screen.
 * It owns only presentation state; the voice service remains the source of truth.
 */
internal class VoiceUiStateController(
    private val activity: Activity,
    private val statusText: TextView,
    private val transcriptText: TextView,
    private val hologramView: SahabHologramView,
    private val toolsPanel: LinearLayout
) {
    private var lastObservedServiceStatus: String? = null
    private var lastObservedPanel: String? = null
    private var lastObservedHologramStyle: String? = null

    fun refresh() {
        val prefs = activity.getSharedPreferences(SahabVoiceService.PREFS, Activity.MODE_PRIVATE)
        val listening = prefs.getBoolean(SahabVoiceService.KEY_LISTENING, false)
        val status = prefs.getString(SahabVoiceService.KEY_STATUS, "جاهز") ?: "جاهز"
        val panel = prefs.getString(SahabVoiceService.KEY_UI_PANEL, "hidden") ?: "hidden"
        val level = prefs.getFloat(SahabVoiceService.KEY_VOICE_LEVEL, 0f)
        val hologramStyle = prefs.getString(SahabHologramView.PREFS_KEY, "crystal") ?: "crystal"

        if (hologramStyle != lastObservedHologramStyle) {
            hologramView.setDesign(hologramStyle)
            lastObservedHologramStyle = hologramStyle
        }

        if (status != lastObservedServiceStatus) {
            statusText.text = status
            lastObservedServiceStatus = status
        }

        hologramView.setInputLevel(level)
        val mode = when {
            !listening -> SahabHologramView.Mode.IDLE
            listOf("تعذر", "خطأ", "منع", "لم أجد").any(status::contains) ->
                SahabHologramView.Mode.ERROR
            listOf("أحلل", "أحلله", "أتحقق", "أنفذ", "فهمت", "أفهم", "أبحث", "أستخرج")
                .any(status::contains) -> SahabHologramView.Mode.THINKING
            else -> SahabHologramView.Mode.LISTENING
        }
        hologramView.setMode(mode)

        val groups = toolsPanel.tag as? List<*> ?: emptyList<Any>()
        val groupsToShow = when (panel) {
            "settings" -> setOf(0)
            "learning" -> setOf(2)
            "diagnostics" -> setOf(3)
            "hidden" -> emptySet()
            else -> setOf(0, 1)
        }
        if (panel == "hidden") {
            toolsPanel.visibility = View.GONE
        } else {
            toolsPanel.visibility = View.VISIBLE
            groups.forEachIndexed { index, item ->
                (item as? View)?.visibility =
                    if (index in groupsToShow) View.VISIBLE else View.GONE
            }
        }

        if (panel != lastObservedPanel) {
            if (panel == "hidden") {
                transcriptText.visibility = View.GONE
            } else {
                transcriptText.visibility = View.VISIBLE
                transcriptText.text = when (panel) {
                    "settings" -> "الإعدادات ظهرت بطلبك الصوتي. قل: أخفِ الأدوات لإغلاقها."
                    "learning" -> "أدوات التعلم متاحة. اختر ذاكرة التعلم لعرض الخبرة المحفوظة."
                    "diagnostics" -> "أدوات التشخيص متاحة. يمكنك فتح سجل سحاب المحلي."
                    else -> "أظهرت أدوات سحاب. قل: أخفِ الأزرار لإخفائها."
                }
            }
            lastObservedPanel = panel
        }
    }
}
