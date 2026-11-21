package com.sahab.assistant

/**
 * Expands everyday Arabic phrasing without changing the meaning or payload
 * of a command. The generated combinations cover common polite/wake-word
 * wrappers around the core actions; app names and package IDs remain dynamic.
 */
object ArabicCommandVocabulary {
    private val leadingWrappers = listOf(
        "لو سمحت", "من فضلك", "يا سحاب", "سحاب", "ممكن", "اريد", "أريد",
        "ابغى", "أبغى", "ابي", "أتمنى", "لو تكرمت"
    ).map { ArabicTextNormalizer.forMatching(it) }.distinct()

    private val trailingWrappers = listOf(
        "لو سمحت", "من فضلك", "يا سحاب", "الحين", "الان", "الآن",
        "رجاء", "رجاءً", "اذا ممكن", "إذا ممكن", "اذا تقدر", "إذا تقدر"
    ).map { ArabicTextNormalizer.forMatching(it) }.distinct()

    private val corePhrases = listOf(
        "افتح", "شغل", "روح", "ارجع", "رجوع", "اطلع", "اصعد", "ارفع",
        "انزل", "نزل", "اكتب", "دوّن", "امل", "ارسل", "ابعث", "اضغط",
        "انقر", "ابحث", "دور", "فتش", "اقرأ", "انسخ", "الصق", "خفّض",
        "زيد", "توقف", "ابدأ", "صور", "اقفل", "اغلق", "انتقل"
    )

    /** More than one thousand natural phrase combinations are supported. */
    val generatedPhraseCount: Int =
        corePhrases.size * leadingWrappers.size * trailingWrappers.size

    fun normalize(raw: String): String {
        var value = ArabicTextNormalizer.forMatching(raw).trim()
        repeat(4) {
            val prefix = leadingWrappers.firstOrNull { value.startsWith("$it ") }
            if (prefix != null) value = value.removePrefix("$prefix ").trim()
            val suffix = trailingWrappers.firstOrNull { value.endsWith(" $it") }
            if (suffix != null) value = value.removeSuffix(" $suffix").trim()
        }
        return value
    }
}
