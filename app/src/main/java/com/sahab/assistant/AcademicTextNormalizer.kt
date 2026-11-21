package com.sahab.assistant

/**
 * Shared normalization for deterministic academic engines.
 *
 * It normalizes Arabic spelling and numerals for matching without removing
 * mathematical operators or changing the original question payload.
 */
internal object AcademicTextNormalizer {
    fun normalize(raw: String): String = normalizeDigits(raw)
        .lowercase()
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ٱ', 'ا')
        .replace('ى', 'ي')
        .replace('ی', 'ي')
        .replace('ک', 'ك')
        .replace("ـ", "")
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun normalizeDigits(raw: String): String = raw.map { character ->
        when (character) {
            in '٠'..'٩' -> ('0'.code + character.code - '٠'.code).toChar()
            in '۰'..'۹' -> ('0'.code + character.code - '۰'.code).toChar()
            '٫' -> '.'
            else -> character
        }
    }.joinToString("")
}
