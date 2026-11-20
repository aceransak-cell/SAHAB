package com.sahab.assistant

import java.text.Normalizer

/**
 * Arabic normalization for intent matching only.
 *
 * Never use this output as dictated text: callers must retain the original
 * transcript for text entry, questions, messages, and OCR handoff.
 */
object ArabicTextNormalizer {
    fun forMatching(raw: String): String {
        if (raw.isBlank()) return ""
        val compatible = Normalizer.normalize(raw, Normalizer.Form.NFKC).replace("%", " بالمية ").replace("٪", " بالمية ")
        val result = StringBuilder(compatible.length)
        compatible.forEach { character ->
            val mapped = when (character) {
                in '٠'..'٩' -> ('0'.code + (character.code - '٠'.code)).toChar()
                in '۰'..'۹' -> ('0'.code + (character.code - '۰'.code)).toChar()
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ى', 'ی' -> 'ي'
                'ک' -> 'ك'
                'ـ' -> null
                else -> character
            } ?: return@forEach
            val type = Character.getType(mapped)
            val isArabicMark = type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt()
            if (!isArabicMark) result.append(mapped)
        }
        return result.toString()
            .lowercase()
            // Keep URL/domain separators for app and website entity extraction.
            .replace(Regex("(?<![a-z0-9])\\.(?![a-z0-9])"), " ")
            .replace(Regex("[\\p{Punct}&&[^./:_@-]]+"), " ")
            .replace(Regex("[،؛؟ـ…]+"), " ")
            .replace(Regex("[\\s\\u00A0]+"), " ")
            .trim()
    }

    /** Returns the original string, not its normalized matching representation. */
    fun preservePayload(raw: String): String = raw.trim()
}
