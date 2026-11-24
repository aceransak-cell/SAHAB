package com.sahab.assistant

/** Explicit vocabulary for voice-controlled presentation surfaces. */
internal object VoiceUiCommand {
    enum class Action(val panel: String) { SHOW_TOOLS("tools"), SHOW_SETTINGS("settings"), SHOW_LEARNING("learning"), SHOW_DIAGNOSTICS("diagnostics"), HIDE("hidden") }
    fun parse(raw: String): Action? {
        val text=ArabicTextNormalizer.forMatching(raw)
        return when {
            listOf("اخف الازرار","اخفي الازرار","اخف الادوات","اخفي الادوات","اغلق اللوحه","اغلق اللوحة","اغلق لوحة الادوات","اخف القائمه","اخف القائمة","اخفي القائمه","اخفي القائمة","اخفاء الازرار","اخفاء الادوات","اخف الواجهة","اخفي الواجهة","hide interface","hide controls").any(text::contains) -> Action.HIDE
            listOf("اعرض الذاكره","اظهر الذاكره","افتح الذاكره","اظهار الذاكره","ذاكرة التعلم").any(text::contains) -> Action.SHOW_LEARNING
            listOf("اعرض التشخيص","اظهر التشخيص","افتح التشخيص","اظهار التشخيص","سجل التشخيص").any(text::contains) -> Action.SHOW_DIAGNOSTICS
            listOf("افتح الاعدادات","اظهر الاعدادات","اعرض الاعدادات","اظهار الاعدادات","لوحة الاعدادات").any(text::contains) -> Action.SHOW_SETTINGS
            listOf("اظهر الازرار","اظهر الادوات","اظهار الازرار","اظهار الادوات","اعرض الازرار","اعرض الادوات","عرض الازرار","عرض الادوات","افتح لوحة الادوات","افتح الادوات","القائمه","القائمة","اظهر الواجهة","اعرض الواجهة","افتح الواجهة","غير الواجهة","بدل الواجهة","show interface","show controls").any(text::contains) -> Action.SHOW_TOOLS
            else -> null
        }
    }
}
