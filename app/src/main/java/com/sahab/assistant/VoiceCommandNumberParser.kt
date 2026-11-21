package com.sahab.assistant

/**
 * Parses numeric values expressed in Arabic voice commands.
 *
 * Kept separate from intent classification so number vocabulary and
 * extraction rules can evolve without changing command precedence.
 */
internal object VoiceCommandNumberParser {
    private val numberWords = mapOf(
        "صفر" to 0, "واحد" to 1, "واحدة" to 1, "احد" to 1, "احدى" to 1,
        "اثنين" to 2, "اثنان" to 2, "اثنتين" to 2, "اثنتان" to 2, "ثنين" to 2, "تنين" to 2, "صفحتين" to 2, "صفحتان" to 2,
        "ثلاثة" to 3, "ثلاث" to 3, "اربعة" to 4, "اربع" to 4,
        "خمسة" to 5, "خمس" to 5, "ستة" to 6, "ست" to 6,
        "سبعة" to 7, "سبع" to 7, "ثمانية" to 8, "ثمان" to 8,
        "تسعة" to 9, "تسع" to 9, "عشرة" to 10, "عشر" to 10
    )

    fun extract(text: String): Int? {
        Regex("(?<!\\d)\\d{1,3}(?!\\d)").find(text)?.value?.toIntOrNull()?.let { return it }
        return text.split(' ').firstNotNullOfOrNull { numberWords[it] }
    }
}
