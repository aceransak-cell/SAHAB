package com.sahab.assistant

/**
 * Dictation is literal by default. Only a recognized command preceded by the
 * explicit assistant wake phrase can interrupt dictation; stop/cancel commands
 * remain available as safety controls.
 */
object DictationModePolicy {
    private val wakePrefix = Regex("^\\s*(?:يا\\s+)?سحاب(?:[،,:؛\\s]+|$)", RegexOption.IGNORE_CASE)

    fun stripWakePrefix(raw: String): String = wakePrefix.replaceFirst(raw, "").trim()

    /**
     * A wake-only utterance is still user content during dictation. Do not turn
     * it into an empty transcript and silently discard it from the active editor.
     */
    fun commandInput(raw: String, dictationActive: Boolean): String {
        val stripped = stripWakePrefix(raw)
        return if (dictationActive && stripped.isBlank()) raw.trim() else stripped
    }

    fun hasExplicitWakePrefix(raw: String): Boolean = wakePrefix.containsMatchIn(raw)

    fun isAlwaysAllowed(command: SahabCommand): Boolean = when (command) {
        SahabCommand.StopDictation,
        SahabCommand.StopListening,
        SahabCommand.CancelTask,
        SahabCommand.StartDictation -> true
        else -> false
    }

    fun shouldExecute(
        raw: String,
        command: SahabCommand,
        hasTaskPlan: Boolean
    ): Boolean {
        if (isAlwaysAllowed(command)) return true
        val recognized = hasTaskPlan || command != SahabCommand.Unknown
        return recognized && hasExplicitWakePrefix(raw)
    }
}
