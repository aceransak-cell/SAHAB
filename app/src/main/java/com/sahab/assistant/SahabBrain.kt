package com.sahab.assistant

/**
 * Typed boundary between speech text and the existing deterministic planners.
 * The interpretation layer never performs Android actions.
 */
enum class SahabIntentDomain {
    CHAT_ASSISTANT,
    APP_LAUNCH,
    APP_SEARCH,
    WEB_SEARCH,
    TEXT_ENTRY,
    TEXT_EDITING,
    DICTATION,
    SCREEN_REFERENCE,
    SCREEN_INTERACTION,
    SCREEN_READING,
    NAVIGATION,
    DEVICE_CONTROL,
    MEDIA_CONTROL,
    CAMERA_OR_OCR,
    CONTACT_ACTION,
    SYSTEM_INFORMATION,
    ACADEMIC_QUERY,
    TASK_CONTROL,
    UNKNOWN
}

data class SahabIntentAnalysis(
    val originalTranscript: String,
    val normalizedTranscript: String,
    val domain: SahabIntentDomain,
    val command: SahabCommand,
    val taskPlan: SahabTaskPlan?,
    /** Heuristic rule-match strength; this is not a calibrated ML probability. */
    val confidence: Float,
    val requiresClarification: Boolean,
    val clarificationReason: String? = null
) {
    val isActionable: Boolean get() = taskPlan != null || command != SahabCommand.Unknown
}

object SahabBrain {
    fun interpret(raw: String): SahabIntentAnalysis {
        val normalized = ArabicTextNormalizer.forMatching(raw)
        if (normalized.isBlank()) {
            return SahabIntentAnalysis(
                raw, normalized, SahabIntentDomain.UNKNOWN, SahabCommand.Unknown,
                null, 0f, false
            )
        }

        // A direct stop request must bypass compound planning entirely so it
        // can never be reinterpreted as another task while automation is active.
        if (StopListeningCommandMatcher.matches(raw)) {
            return SahabIntentAnalysis(
                originalTranscript = raw,
                normalizedTranscript = normalized,
                domain = SahabIntentDomain.TASK_CONTROL,
                command = SahabCommand.StopListening,
                taskPlan = null,
                confidence = 1f,
                requiresClarification = false
            )
        }

        // Keep compound planning ahead of single-command parsing. The original
        // transcript is retained independently for exact payload extraction.
        val plan = SahabTaskPlanner.plan(raw)
        val command = VoiceCommandParser.parse(raw)
        val domain = when {
            plan != null -> domainForPlan(plan)
            else -> domainForCommand(command)
        }
        val known = domain != SahabIntentDomain.UNKNOWN
        val confidence = when {
            plan != null && plan.actions.isNotEmpty() -> 0.94f
            known -> 0.88f
            else -> 0f
        }
        val clarification = !known && looksLikeIncompleteAction(normalized)
        return SahabIntentAnalysis(
            originalTranscript = raw,
            normalizedTranscript = normalized,
            domain = domain,
            command = command,
            taskPlan = plan,
            confidence = confidence,
            requiresClarification = clarification,
            clarificationReason = if (clarification) "MISSING_TARGET_OR_ARGUMENT" else null
        )
    }

    private fun domainForPlan(plan: SahabTaskPlan): SahabIntentDomain {
        val actions = plan.actions
        return when {
            actions.any { it == SahabTaskAction.OpenChatGPT } -> SahabIntentDomain.CHAT_ASSISTANT
            actions.any { it is SahabTaskAction.SearchCurrentApp || it is SahabTaskAction.SearchInApp } ->
                SahabIntentDomain.APP_SEARCH
            actions.any { it is SahabTaskAction.OpenInstalledApp } -> SahabIntentDomain.APP_LAUNCH
            actions.any { it is SahabTaskAction.OpenUrl } -> SahabIntentDomain.WEB_SEARCH
            actions.any { it is SahabTaskAction.TypeText } -> SahabIntentDomain.TEXT_ENTRY
            else -> SahabIntentDomain.UNKNOWN
        }
    }

    private fun domainForCommand(command: SahabCommand): SahabIntentDomain = when (command) {
        SahabCommand.OpenChatGPT -> SahabIntentDomain.CHAT_ASSISTANT
        is SahabCommand.TypeText -> SahabIntentDomain.TEXT_ENTRY
        SahabCommand.SendMessage, SahabCommand.CopySelection,
        SahabCommand.CopyChatGptCodeBlock, SahabCommand.PasteIntoField,
        SahabCommand.SelectAllText, is SahabCommand.SelectTextRange,
        SahabCommand.DeletePreviousWord, SahabCommand.DeleteSelection,
        SahabCommand.DeleteAllText, SahabCommand.InsertNewLine, SahabCommand.UndoTextEdit,
        is SahabCommand.ReplaceText, SahabCommand.DismissKeyboard ->
            SahabIntentDomain.TEXT_EDITING
        SahabCommand.OpenChatGPTAndTermux -> SahabIntentDomain.APP_LAUNCH
        SahabCommand.StartDictation, SahabCommand.StopDictation -> SahabIntentDomain.DICTATION
        SahabCommand.TapReference, is SahabCommand.TapOrdinal -> SahabIntentDomain.SCREEN_REFERENCE
        is SahabCommand.Tap, is SahabCommand.LongPress, is SahabCommand.Drag ->
            SahabIntentDomain.SCREEN_INTERACTION
        SahabCommand.ReadScreen, SahabCommand.ReadResults -> SahabIntentDomain.SCREEN_READING
        SahabCommand.ReadAndSummarizeCurrentArticle -> SahabIntentDomain.WEB_SEARCH
        is SahabCommand.Scroll, is SahabCommand.Navigate -> SahabIntentDomain.NAVIGATION
        SahabCommand.ReturnToPreviousApp -> SahabIntentDomain.NAVIGATION
        is SahabCommand.Brightness, is SahabCommand.BrightnessAdjust,
        SahabCommand.BrightnessUp, SahabCommand.BrightnessDown,
        is SahabCommand.Volume, is SahabCommand.VolumeAdjust -> SahabIntentDomain.DEVICE_CONTROL
        is SahabCommand.MediaControl, is SahabCommand.PlayMusic -> SahabIntentDomain.MEDIA_CONTROL
        SahabCommand.StartQuestionCapture, SahabCommand.ImportQuestionImage,
        SahabCommand.StopQuestionCapture -> SahabIntentDomain.CAMERA_OR_OCR
        is SahabCommand.CallContact -> SahabIntentDomain.CONTACT_ACTION
        is SahabCommand.SystemStatus -> SahabIntentDomain.SYSTEM_INFORMATION
        SahabCommand.ShowLearningSummary, SahabCommand.ClearLearningMemory,
        SahabCommand.ShowDiagnostics, SahabCommand.ClearDiagnostics -> SahabIntentDomain.TASK_CONTROL
        is SahabCommand.AcademicQuestion -> SahabIntentDomain.ACADEMIC_QUERY
        SahabCommand.CancelTask, SahabCommand.StopListening -> SahabIntentDomain.TASK_CONTROL
        SahabCommand.Unknown -> SahabIntentDomain.UNKNOWN
    }

    private fun looksLikeIncompleteAction(text: String): Boolean {
        val startsWithAction = listOf(
            "افتح", "شغل", "ابحث", "دور", "فتش", "اضغط", "انقر",
            "اكتب", "ارسل", "اتصل", "اسحب", "انقل", "روح", "انتقل"
        ).any { text == it || text.startsWith("$it ") }
        return startsWithAction && text.split(' ').size <= 2
    }
}
