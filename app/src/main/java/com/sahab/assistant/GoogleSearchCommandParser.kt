package com.sahab.assistant

internal object GoogleSearchCommandParser {
    fun parse(raw: String): SahabCommand.SearchWeb? {
        val text = ArabicCommandVocabulary.normalize(raw).trim()
        if (text.isBlank()) return null
        if (listOf(" ثم ", " وبعدها ", " وبعد ذلك ").any(text::contains)) return null
        val patterns = listOf(
            Regex("^(?:ابحث|دور|فتش)(?:\\s+لي)?\\s+(?:في|داخل)\\s+(?:قوقل|جوجل|غوغل|google)\\s+(?:عن\\s+)?(.+)$"),
            Regex("^(?:ابحث|دور|فتش)(?:\\s+لي)?\\s+(?:عن|على|علي)\\s+(.+?)\\s+(?:في|على|داخل)\\s+(?:قوقل|جوجل|غوغل|google)$"),
            Regex("^(?:google\\s+search|search\\s+google\\s+for|search\\s+the\\s+web\\s+for)\\s+(.+)$")
        )
        val query = patterns.firstNotNullOfOrNull { it.find(text)?.groupValues?.getOrNull(1) }
            ?.trim()?.takeIf { it.length >= 2 } ?: return null
        return SahabCommand.SearchWeb(VoiceCommandParser.removeEmoji(query).trim())
            .takeIf { it.query.isNotBlank() }
    }
}
