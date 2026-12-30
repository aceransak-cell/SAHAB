package com.sahab.assistant

/** Native workflow replacing Python content-agent orchestration. Export/publish adapters are explicit gates. */
internal object ContentProductionPlanner {
    enum class Stage { RESEARCH, SOURCE_REVIEW, SCRIPT, STORYBOARD, IMAGE_RIGHTS_REVIEW, SYSTEM_VOICE, CAPTIONS, VIDEO_COMPOSITION, HUMAN_REVIEW, EXPORT, PUBLISH }
    enum class State { READY, REQUIRES_USER_REVIEW, NOT_IMPLEMENTED, BLOCKED }
    data class Step(val stage: Stage, val state: State, val description: String, val dependsOn: Set<Stage> = emptySet())
    data class Plan(val title: String, val languageTag: String, val steps: List<Step>, val note: String)

    fun create(title: String, languageTag: String = "ar"): Plan? {
        val clean = title.trim().take(240)
        if (clean.isBlank()) return null
        val steps = listOf(
            Step(Stage.RESEARCH, State.READY, "جمع المصادر وروابطها وتواريخها."),
            Step(Stage.SOURCE_REVIEW, State.REQUIRES_USER_REVIEW, "التحقق من المصادر والتعارضات.", setOf(Stage.RESEARCH)),
            Step(Stage.SCRIPT, State.READY, "إعداد نص موثق وفصل الحقائق عن الاستنتاجات.", setOf(Stage.SOURCE_REVIEW)),
            Step(Stage.STORYBOARD, State.READY, "تقسيم السيناريو إلى مشاهد.", setOf(Stage.SCRIPT)),
            Step(Stage.IMAGE_RIGHTS_REVIEW, State.REQUIRES_USER_REVIEW, "التحقق من رخص الصور والمؤلف والمصدر.", setOf(Stage.STORYBOARD)),
            Step(Stage.SYSTEM_VOICE, State.READY, "توليد WAV لكل مشهد عبر Android TextToSpeech المحلي عند توفر صوت اللغة.", setOf(Stage.SCRIPT)),
            Step(Stage.CAPTIONS, State.READY, "توليد SRT بتوقيت مقاس من ملفات WAV لكل مشهد.", setOf(Stage.SYSTEM_VOICE)),
            Step(Stage.VIDEO_COMPOSITION, State.READY, "تركيب صور المشاهد والصوت مع ترجمة عربية محروقة داخل MP4 عبر Media3؛ يحتاج صورة محلية معتمدة لكل مشهد.", setOf(Stage.STORYBOARD, Stage.CAPTIONS, Stage.IMAGE_RIGHTS_REVIEW)),
            Step(Stage.HUMAN_REVIEW, State.REQUIRES_USER_REVIEW, "مراجعة المحتوى قبل التصدير.", setOf(Stage.VIDEO_COMPOSITION)),
            Step(Stage.EXPORT, State.READY, "تصدير MP4 محلياً ومشاركة الملف مع SRT وبيانات المصادر والرخص.", setOf(Stage.HUMAN_REVIEW)),
            Step(Stage.PUBLISH, State.BLOCKED, "يتطلب YouTube Data API/OAuth وموافقة صريحة.", setOf(Stage.EXPORT))
        )
        return Plan(clean, languageTag.take(20), steps, "لا ينفذ المخطط النشر أو التصدير تلقائياً.")
    }
}
