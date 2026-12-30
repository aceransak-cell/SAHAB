package com.sahab.assistant

/** Deterministic first-draft writer: every factual narration sentence is copied from a source excerpt/title. */
internal object SourceGroundedScriptAgent {
    data class Scene(val number: Int, val narration: String, val sourceIds: List<String>, val sourceUrls: List<String>)
    data class Draft(val title: String, val languageTag: String, val scenes: List<Scene>, val limitations: List<String>)

    fun draft(brief: ResearchEvidenceLedger.Brief, maxScenes: Int = 8): Draft? {
        if (!ResearchEvidenceLedger.validate(brief) || brief.sources.isEmpty()) return null
        val limit = maxScenes.coerceIn(1, 12)
        val scenes = brief.sources.take(limit).mapIndexed { index, source ->
            val factualText = source.excerpt.ifBlank { source.title }
                .replace(Regex("\\s+"), " ").trim().take(700)
            Scene(
                number = index + 1,
                narration = factualText,
                sourceIds = listOf(source.id),
                sourceUrls = listOf(source.uri)
            )
        }
        return Draft(
            title = brief.topic,
            languageTag = "ar",
            scenes = scenes,
            limitations = listOf(
                "هذه مسودة أولية وليست تحققاً مستقلاً من صحة المصدر.",
                "المقاطع المنقولة من الملخصات تحتفظ برابط مصدرها؛ راجع المصدر الأصلي قبل النشر.",
                "لم تُضف حقائق أو أرقام غير موجودة في بيانات المصادر."
            )
        )
    }

    fun render(draft: Draft): String = buildString {
        appendLine("عنوان الفيديو: " + draft.title)
        draft.scenes.forEach { scene ->
            appendLine()
            appendLine("المشهد " + scene.number)
            appendLine("التعليق الصوتي: " + scene.narration)
            appendLine("المصادر: " + scene.sourceUrls.joinToString(" | "))
        }
        appendLine()
        appendLine("ملاحظات المراجعة:")
        draft.limitations.forEach { appendLine("- " + it) }
    }
}
