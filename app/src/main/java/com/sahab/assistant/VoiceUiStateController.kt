package com.sahab.assistant

import android.app.Activity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/** Renders persisted voice-service state into the main screen. */
internal class VoiceUiStateController(
    private val activity:Activity,
    private val root:View,
    private val statusText:TextView,
    private val transcriptText:TextView,
    private val hologramView:SahabHologramView,
    private val toolsPanel:LinearLayout
) {
    private var lastStatus:String?=null
    private var lastPanel:String?=null
    private var lastStyle:String?=null
    private var lastAppearance:String?=null
    fun refresh() {
        val prefs=activity.getSharedPreferences(SahabVoiceService.PREFS,Activity.MODE_PRIVATE)
        val listening=prefs.getBoolean(SahabVoiceService.KEY_LISTENING,false)
        val status=prefs.getString(SahabVoiceService.KEY_STATUS,"جاهز") ?: "جاهز"
        val panel=prefs.getString(SahabVoiceService.KEY_UI_PANEL,"hidden") ?: "hidden"
        val level=prefs.getFloat(SahabVoiceService.KEY_VOICE_LEVEL,0f)
        val style=prefs.getString(SahabHologramView.PREFS_KEY,"nebula") ?: "nebula"
        val appearance = "${SahabInterfaceTheme.currentMode(activity).key}:${SahabInterfaceTheme.isLight(activity)}"
        if(style!=lastStyle) {
            hologramView.setDesign(SahabHologramView.Design.fromKey(style))
            lastStyle=style
        }
        if(style!=lastStyle || appearance!=lastAppearance) {
            SahabInterfaceTheme.apply(root, hologramView.currentDesignKey().let {
                SahabHologramView.Design.fromKey(it)
            })
            lastAppearance=appearance
        }
        if(status!=lastStatus) { statusText.text=status; lastStatus=status }
        hologramView.setInputLevel(level)
        hologramView.setMode(when {
            !listening -> SahabHologramView.Mode.IDLE
            listOf("تعذر", "خطأ", "منع", "لم أجد").any(status::contains) ->
                SahabHologramView.Mode.ERROR
            listOf("يتحدث", "أتحدث", "أنطق", "النطق الصوتي", "الرد الصوتي", "يقرأ بصوت")
                .any(status::contains) -> SahabHologramView.Mode.SPEAKING
            listOf("أحلل", "أحلله", "أتحقق", "أنفذ", "فهمت", "أفهم", "أبحث", "أستخرج")
                .any(status::contains) -> SahabHologramView.Mode.THINKING
            else -> SahabHologramView.Mode.LISTENING
        })
        val groups=toolsPanel.tag as? List<*> ?: emptyList<Any>()
        val show=when(panel) { "settings"->setOf(0); "learning"->setOf(2); "diagnostics"->setOf(3); "hidden"->emptySet(); else->setOf(0,1) }
        if(panel=="hidden") toolsPanel.visibility=View.GONE else {
            toolsPanel.visibility=View.VISIBLE
            groups.forEachIndexed { i,item -> (item as? View)?.visibility=if(i in show) View.VISIBLE else View.GONE }
        }
        if(panel!=lastPanel) {
            if(panel=="hidden") transcriptText.visibility=View.GONE else {
                transcriptText.visibility=View.VISIBLE
                transcriptText.text=when(panel) {
                    "settings"->"الإعدادات ظهرت بطلبك الصوتي. قل: أخفِ الأدوات لإغلاقها."
                    "learning"->"أدوات التعلم متاحة. اختر ذاكرة التعلم لعرض الخبرة المحفوظة."
                    "diagnostics"->"أدوات التشخيص متاحة. يمكنك فتح سجل سحاب المحلي."
                    else->"أظهرت أدوات سحاب. قل: أخفِ الأزرار لإخفائها."
                }
            }
            lastPanel=panel
        }
    }
}
