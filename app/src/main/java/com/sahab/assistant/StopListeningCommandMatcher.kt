package com.sahab.assistant

/**
 * Recognizes explicit commands addressed to SAHAB that must stop the voice
 * service, including an in-flight task. Matching is exact after normalization
 * so ordinary sentences containing words such as "stop" are not intercepted.
 */
internal object StopListeningCommandMatcher {
    private val phrases = setOf(
        "توقف",
        "توقف يا سحاب",
        "يا سحاب توقف",
        "سحاب توقف",
        "اوقف يا سحاب",
        "يا سحاب اوقف",
        "سحاب اوقف",
        "وقف يا سحاب",
        "يا سحاب وقف",
        "سحاب وقف",
        "اسكت يا سحاب",
        "يا سحاب اسكت",
        "سحاب اسكت",
        "اوقف سحاب",
        "وقف سحاب",
        "توقف عن العمل",
        "اوقف العمل",
        "توقف عن الاستماع",
        "اوقف الاستماع",
        "وقف الاستماع",
        "ايقاف الاستماع",
        "كفى يا سحاب",
        "يكفي يا سحاب",
        "بس يا سحاب",
        "خلاص يا سحاب",
        "اقفل سحاب",
        "اطفئ سحاب",
        "stop listening",
        "stop sahab",
        "stop sahab assistant"
    ).map(ArabicTextNormalizer::forMatching).toSet()

    fun matches(raw: String): Boolean {
        val normalized = ArabicTextNormalizer.forMatching(raw)
        return normalized in phrases
    }
}
