package com.sahab.assistant

/**
 * Session gate for the Arabic wake word.
 *
 * "سحاب" activates command handling for the current listening session only.
 * Once activated, ordinary commands are accepted without repeating the wake word.
 */
object WakeWordPolicy {
    sealed class Decision {
        data object IgnoredUntilWakeWord : Decision()
        data object WaitingForCommand : Decision()
        data class Command(val text: String) : Decision()
    }

    class Session {
        @Volatile
        private var activated = false

        fun isActivated(): Boolean = activated

        @Synchronized
        fun accept(transcript: String): Decision {
            val raw = transcript.trim()
            if (raw.isBlank()) return Decision.IgnoredUntilWakeWord

            val command = removeWakePrefix(raw)
            val containsWakeWord = command != null

            if (!activated) {
                if (!containsWakeWord) return Decision.IgnoredUntilWakeWord
                activated = true
                return command
                    ?.takeIf { it.isNotBlank() }
                    ?.let(Decision::Command)
                    ?: Decision.WaitingForCommand
            }

            if (containsWakeWord) {
                return command
                    ?.takeIf { it.isNotBlank() }
                    ?.let(Decision::Command)
                    ?: Decision.WaitingForCommand
            }

            return Decision.Command(raw)
        }

        @Synchronized
        fun reset() {
            activated = false
        }
    }

    /**
     * Removes only a wake phrase at the beginning of the original transcript.
     * Matching is performed without rewriting the source string, so the
     * returned command keeps its original characters and offsets.
     */
    private fun removeWakePrefix(value: String): String? {
        val diacritic = "[\\u064B-\\u065F\\u0670]*"
        val wakeWord = "س$diacritic ح$diacritic ا$diacritic ب$diacritic"
            .replace(" ", "")
        val pattern = Regex("^\\s*(?:يا\\s+)?$wakeWord(?:\\s+|$)")
        val match = pattern.find(value) ?: return null
        return value.substring(match.range.last + 1).trim()
    }
}
