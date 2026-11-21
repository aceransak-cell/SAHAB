package com.sahab.assistant

/** Small explicit vocabulary for voice-controlled presentation surfaces. */
internal object VoiceUiCommand {
    enum class Action(val panel: String) {
        SHOW_TOOLS("tools"),
        SHOW_SETTINGS("settings"),
        SHOW_LEARNING("learning"),
        SHOW_DIAGNOSTICS("diagnostics"),
        HIDE("hidden")
    }

    fun parse(raw: String): Action? {
        val text = ArabicTextNormalizer.forMatching(raw)
        return when {
            listOf("اخف الازرار", "اخفي الازرار", "اخف الادوات", "اخفي الادوات",
                "اغلق اللوحه", "اغلق لوحة الادوات", "اخف القائمه", "اخفي القائمه")
                .any { phrase -> text.contains(phrase) } -> Action.HIDE
            listOf("اعرض الذاكره", "اظهر الذاكره", "افتح الذاكره", "ذاكرة التعلم")
                .any { phrase -> text.contains(phrase) } -> Action.SHOW_LEARNING
            listOf("اعرض التشخيص", "اظهر التشخيص", "افتح التشخيص", "سجل التشخيص")
                .any { phrase -> text.contains(phrase) } -> Action.SHOW_DIAGNOSTICS
            listOf("افتح الاعدادات", "اظهر الاعدادات", "اعرض الاعدادات", "لوحة الاعدادات")
                .any { phrase -> text.contains(phrase) } -> Action.SHOW_SETTINGS
            listOf("اظهر الازرار", "اظهر الادوات", "اعرض الادوات", "افتح لوحة الادوات",
                "افتح الادوات", "القائمه")
                .any { phrase -> text.contains(phrase) } -> Action.SHOW_TOOLS
            else -> null
        }
    }
}
