package com.sahab.assistant

import kotlin.math.min

/**
 * Conservative fallback for short standalone voice commands.
 *
 * The existing parser always runs first. Fuzzy matching is intentionally
 * limited to short utterances so it cannot reinterpret task payloads,
 * names, messages, or ordinary conversation as system actions.
 */
internal object VoiceCommandFuzzyMatcher {
    private data class Candidate(
        val phrases: List<String>,
        val command: SahabCommand
    )

    private val candidates = listOf(
        Candidate(listOf("رجوع", "عودة", "للخلف", "ارجع", "وراء", "back", "go back", "return"),
            SahabCommand.Navigate(SahabCommand.Navigation.BACK)),
        Candidate(listOf("الرئيسية", "الشاشة الرئيسية", "البداية", "هوم", "home", "go home", "main screen"),
            SahabCommand.Navigate(SahabCommand.Navigation.HOME)),
        Candidate(listOf("التطبيقات الحديثة", "التطبيقات الاخيرة", "التطبيقات المفتوحة", "recent apps", "task switcher"),
            SahabCommand.Navigate(SahabCommand.Navigation.RECENTS)),
        Candidate(listOf("مرر لأعلى", "مرر للاعلى", "للأعلى", "للاعلي", "scroll up", "swipe up", "go up"),
            SahabCommand.Scroll(SahabCommand.Direction.UP, 1)),
        Candidate(listOf("مرر لأسفل", "مرر للاسفل", "للأسفل", "للاسفل", "scroll down", "swipe down", "go down"),
            SahabCommand.Scroll(SahabCommand.Direction.DOWN, 1)),
        Candidate(listOf("إرسال", "ارسل", "أرسل", "ابعث", "ارسل الرسالة", "send", "submit"),
            SahabCommand.SendMessage),
        Candidate(listOf("أوقف الفيديو", "اوقف الفيديو", "وقف التشغيل", "إيقاف", "توقف", "pause", "stop"),
            SahabCommand.MediaControl(SahabCommand.MediaAction.PAUSE)),
        Candidate(listOf("شغل الفيديو", "استأنف", "اكمل التشغيل", "play", "resume"),
            SahabCommand.MediaControl(SahabCommand.MediaAction.PLAY))
    )

    fun match(raw: String): SahabCommand? {
        val text = normalize(raw)
        if (text.isBlank() || text.length > MAX_INPUT_LENGTH) return null
        // Only match a short command utterance, never a sentence with payload.
        if (text.split(Regex("\\s+")).size > MAX_WORDS) return null

        var bestCommand: SahabCommand? = null
        var bestDistance = Int.MAX_VALUE
        var bestLimit = 0
        var ambiguousBest = false

        for (candidate in candidates) {
            for (phrase in candidate.phrases) {
                val expected = normalize(phrase)
                val limit = allowedDistance(expected)
                val distance = levenshtein(text, expected)
                if (distance > limit) continue

                when {
                    distance < bestDistance -> {
                        bestDistance = distance
                        bestLimit = limit
                        bestCommand = candidate.command
                        ambiguousBest = false
                    }
                    distance == bestDistance && candidate.command != bestCommand -> {
                        // Do not let declaration order decide between different actions.
                        ambiguousBest = true
                    }
                }
            }
        }

        // Reject ambiguous/weak matches rather than executing a guess.
        return bestCommand?.takeIf { bestDistance <= bestLimit && !ambiguousBest }
    }

    private fun normalize(value: String): String =
        ArabicCommandVocabulary.normalize(value)
            .lowercase()
            .replace(Regex("[\\p{Punct}؟،؛:!]+"), " ")
            // ASR often stretches a letter for emphasis (رجوووع). Keep at
            // most two copies so one elongated sound costs only one edit.
            .replace(Regex("([\\p{L}])\\1{2,}")) { it.value.take(2) }
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun allowedDistance(value: String): Int = when {
        value.length <= 4 -> 1
        value.length <= 8 -> 2
        value.length <= 15 -> 2
        else -> 3
    }

    private fun levenshtein(left: String, right: String): Int {
        if (left == right) return 0
        if (left.isEmpty()) return right.length
        if (right.isEmpty()) return left.length

        var previous = IntArray(right.length + 1) { it }
        var current = IntArray(right.length + 1)

        for (i in left.indices) {
            current[0] = i + 1
            for (j in right.indices) {
                val substitution = previous[j] + if (left[i] == right[j]) 0 else 1
                current[j + 1] = min(
                    min(previous[j + 1] + 1, current[j] + 1),
                    substitution
                )
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[right.length]
    }

    private const val MAX_INPUT_LENGTH = 32
    private const val MAX_WORDS = 4
}
