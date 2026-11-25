package com.sahab.assistant

internal object GoogleSearchCommandParser {
    fun parse(raw: String): SahabCommand.SearchWeb? {
        val text = ArabicCommandVocabulary.normalize(raw).trim()
        if (text.isBlank()) return null
        if (listOf(" ثم ", " وبعدها ", " وبعد ذلك ").any(text::contains)) return null

        val explicitPatterns = listOf(
            Regex("^(?:ابحث|دور|فتش)(?:\\s+لي)?\\s+(?:في|داخل)\\s+(?:قوقل|جوجل|غوغل|google)\\s+(?:عن\\s+)?(.+)$"),
            Regex("^(?:ابحث|دور|فتش)(?:\\s+لي)?\\s+(?:عن|على|علي)\\s+(.+?)\\s+(?:في|على|داخل)\\s+(?:قوقل|جوجل|غوغل|google)$"),
            Regex("^(?:google\\s+search|search\\s+google\\s+for|search\\s+the\\s+web\\s+for)\\s+(.+)$")
        )
        val explicitQuery = explicitPatterns.firstNotNullOfOrNull {
            it.find(text)?.groupValues?.getOrNull(1)
        }?.trim()
        if (!explicitQuery.isNullOrBlank()) return command(explicitQuery)

        val internetQuery = Regex(
            "^(?:ابحث|دور|فتش)(?:\\s+لي)?\\s+(?:في|على)\\s+(?:النت|الانترنت|الإنترنت|الويب)\\s+(?:عن|على|علي)?\\s*(.+)$"
        ).find(text)?.groupValues?.get(1)?.trim()
        if (!internetQuery.isNullOrBlank()) return command(internetQuery)

        val genericQuery = Regex(
            "^(?:ابحث|دور|فتش)(?:\\s+لي)?\\s+(?:عن|على|علي)\\s+(.+)$"
        ).find(text)?.groupValues?.get(1)?.trim()
            ?: Regex("^(?:search|look up|find)\\s+(.+)$", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.get(1)?.trim()
            ?: return null

        if (isExplicitInAppSearch(text, genericQuery)) return null
        return command(genericQuery)
    }

    private fun isExplicitInAppSearch(fullText: String, query: String): Boolean {
        if (listOf("التطبيق الحالي", "التطبيق المفتوح", "الشاشة الحالية", "داخل التطبيق", "في التطبيق").any(fullText::contains)) {
            return true
        }
        val suffix = Regex("\\s+(?:في|داخل)\\s+(.+)$")
            .find(query)?.groupValues?.get(1)?.trim()
            ?: return false
        val aliases = AppAliasCatalog.aliases.keys + AppAliasCatalog.aliases.values
        fun normalizeSource(value: String): String = AppCatalog.normalize(
            value.trim()
                .removePrefix("تطبيق ")
                .removePrefix("التطبيق ")
                .removePrefix("برنامج ")
        )
        val normalizedSuffix = normalizeSource(suffix)
        if (aliases.any { normalizeSource(it) == normalizedSuffix }) return true
        val parts = suffix.split(Regex("\\s+و\\s*")).map { normalizeSource(it) }
        return parts.size in 2..4 && parts.all { part ->
            aliases.any { normalizeSource(it) == part }
        }
    }

    private fun command(query: String): SahabCommand.SearchWeb? =
        VoiceCommandParser.removeEmoji(query).trim()
            .takeIf { it.length >= 2 }
            ?.let { SahabCommand.SearchWeb(it) }
}
