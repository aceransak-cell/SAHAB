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

enum class SahabGoalOperation {
    OPEN_APPLICATION,
    OPEN_RESOURCE,
    SEARCH,
    READ,
    SUMMARIZE,
    ENTER_TEXT,
    EDIT_TEXT,
    SEND,
    INTERACT_WITH_SCREEN,
    NAVIGATE,
    CONTROL_DEVICE,
    CONTROL_MEDIA,
    CAPTURE_OR_ANALYZE,
    CONTACT_ACTION,
    QUERY_INFORMATION,
    MANAGE_ASSISTANT,
    STOP,
    UNKNOWN
}

enum class SahabGoalRisk {
    REVERSIBLE,
    CONTEXT_DEPENDENT,
    NON_IDEMPOTENT,
    UNKNOWN
}

enum class SahabGoalConstraint {
    REQUIRE_FRESH_CONTEXT,
    PRESERVE_VERBATIM_PAYLOAD,
    NO_AUTOMATIC_REPLAY,
    CLARIFICATION_REQUIRED
}

enum class SahabRequiredEvidence {
    APP_IN_FOREGROUND,
    SEARCH_RESULTS_VISIBLE,
    TEXT_VISIBLE_IN_FIELD,
    MESSAGE_VISIBLE_AFTER_SEND,
    SCREEN_CHANGED,
    EXTERNAL_PAGE_VISIBLE,
    FRESH_SCREEN_CONTEXT,
    NONE
}

/**
 * Per-step contract derived only from an action the executor already supports.
 * Dependencies refer to task-graph step IDs; evidence names the postcondition
 * required before the task may advance.
 */
data class SahabGoalRequirement(
    val stepId: String,
    val operation: SahabGoalOperation,
    val target: String? = null,
    val input: String? = null,
    val dependsOn: Set<String> = emptySet(),
    val preconditions: Set<SahabRequiredEvidence> = emptySet(),
    val requiredEvidence: SahabRequiredEvidence = SahabRequiredEvidence.NONE,
    val risk: SahabGoalRisk = SahabGoalRisk.UNKNOWN
)

/**
 * Ephemeral, typed description of the outcome requested by the user.
 *
 * Payload and target may contain private user content. Keep this object in
 * memory for the active interpretation only; never persist or log it.
 * This frame describes intent and risk signals, it does not authorize actions.
 */
data class SahabGoalFrame(
    val operations: List<SahabGoalOperation>,
    val target: String? = null,
    val payload: String? = null,
    val requestedOutcome: String? = null,
    val requiresFreshContext: Boolean = false,
    val preservesVerbatimPayload: Boolean = false,
    val constraints: Set<SahabGoalConstraint> = emptySet(),
    val risk: SahabGoalRisk = SahabGoalRisk.UNKNOWN,
    val requirements: List<SahabGoalRequirement> = emptyList(),
    val finalRequiredEvidence: SahabRequiredEvidence = SahabRequiredEvidence.NONE,
    val isComplete: Boolean = false
) {
    val primaryOperation: SahabGoalOperation
        get() = operations.firstOrNull() ?: SahabGoalOperation.UNKNOWN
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
    val clarificationReason: String? = null,
    val goal: SahabGoalFrame = SahabGoalFrame(emptyList())
) {
    val isActionable: Boolean get() = taskPlan != null || command != SahabCommand.Unknown
}

object SahabBrain {
    fun interpret(raw: String): SahabIntentAnalysis {
        val normalized = ArabicTextNormalizer.forMatching(raw)
        if (normalized.isBlank()) {
            return SahabIntentAnalysis(
                raw, normalized, SahabIntentDomain.UNKNOWN, SahabCommand.Unknown,
                null, 0f, false, goal = SahabGoalFrame(emptyList(), isComplete = false)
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
                requiresClarification = false,
                goal = SahabGoalFrame(
                    operations = listOf(SahabGoalOperation.STOP),
                    requestedOutcome = "إيقاف الاستماع",
                    risk = SahabGoalRisk.REVERSIBLE,
                    isComplete = true
                )
            )
        }

        // Keep compound planning ahead of single-command parsing. The original
        // transcript is retained independently for exact payload extraction.
        val plan = SahabTaskPlanner.plan(raw)
        val unresolvedMultiSource = SahabTaskPlanner.isUnresolvedMultiSourceSearch(raw)
        val command = if (unresolvedMultiSource) {
            SahabCommand.Unknown
        } else {
            VoiceCommandParser.parse(raw)
        }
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
        val clarification = unresolvedMultiSource ||
            (!known && looksLikeIncompleteAction(normalized))
        return SahabIntentAnalysis(
            originalTranscript = raw,
            normalizedTranscript = normalized,
            domain = domain,
            command = command,
            taskPlan = plan,
            confidence = confidence,
            requiresClarification = clarification,
            clarificationReason = when {
                unresolvedMultiSource -> "UNRESOLVED_SEARCH_SOURCE"
                clarification -> "MISSING_TARGET_OR_ARGUMENT"
                else -> null
            },
            goal = buildGoalFrame(command, plan, domain, clarification)
        )
    }


    private fun buildGoalFrame(
        command: SahabCommand,
        plan: SahabTaskPlan?,
        domain: SahabIntentDomain,
        requiresClarification: Boolean
    ): SahabGoalFrame {
        val graphValidation = plan?.graph?.validate(plan.actions)
        val orderedSteps = graphValidation?.orderedSteps.orEmpty()
        val plannedActions = orderedSteps.map { it.action }
        val requirements = orderedSteps.map(::requirementForStep)
        val operations = plannedActions.map(::operationForAction)
            .takeIf { it.isNotEmpty() }
            ?: if (command == SahabCommand.ReadAndSummarizeCurrentArticle) {
                listOf(SahabGoalOperation.READ, SahabGoalOperation.SUMMARIZE)
            } else {
                listOf(operationForDomain(domain, command))
            }

        val target = plannedActions.firstNotNullOfOrNull { action ->
            when (action) {
                is SahabTaskAction.OpenInstalledApp -> action.spokenName
                is SahabTaskAction.SearchInApp -> action.spokenName
                is SahabTaskAction.SearchCurrentApp -> "التطبيق الحالي"
                is SahabTaskAction.ClickScreenElement -> action.target
                is SahabTaskAction.OpenUrl -> action.label
                else -> null
            }
        } ?: when (command) {
            is SahabCommand.Tap -> command.target
            is SahabCommand.LongPress -> command.target
            is SahabCommand.Drag -> command.source
            is SahabCommand.CallContact -> command.name
            else -> null
        }

        val payload = plannedActions.firstNotNullOfOrNull { action ->
            when (action) {
                is SahabTaskAction.TypeText -> action.text
                is SahabTaskAction.SearchInApp -> action.query
                is SahabTaskAction.SearchCurrentApp -> action.query
                else -> null
            }
        } ?: when (command) {
            is SahabCommand.TypeText -> command.text
            is SahabCommand.PlayMusic -> command.query
            is SahabCommand.AcademicQuestion -> command.query
            is SahabCommand.SearchWeb -> command.query
            is SahabCommand.ReplaceText -> command.newText
            else -> null
        }

        val needsFreshContext = if (plan != null) {
            requirements.any { it.risk == SahabGoalRisk.CONTEXT_DEPENDENT }
        } else (command is SahabCommand.Tap ||
            command is SahabCommand.TapOrdinal ||
            command == SahabCommand.TapReference ||
            command is SahabCommand.Scroll ||
            command == SahabCommand.ReadScreen ||
            command == SahabCommand.ReadResults ||
            command == SahabCommand.ReadAndSummarizeCurrentArticle)

        val nonIdempotent = if (plan != null) {
            requirements.any { it.risk == SahabGoalRisk.NON_IDEMPOTENT }
        } else isNonIdempotent(command)

        val risk = when {
            nonIdempotent -> SahabGoalRisk.NON_IDEMPOTENT
            needsFreshContext -> SahabGoalRisk.CONTEXT_DEPENDENT
            domain == SahabIntentDomain.UNKNOWN -> SahabGoalRisk.UNKNOWN
            else -> SahabGoalRisk.REVERSIBLE
        }

        val preservesVerbatimPayload = if (plan != null) {
            requirements.any { it.operation == SahabGoalOperation.ENTER_TEXT }
        } else command is SahabCommand.TypeText
        val constraints = buildSet {
            if (needsFreshContext) add(SahabGoalConstraint.REQUIRE_FRESH_CONTEXT)
            if (preservesVerbatimPayload) add(SahabGoalConstraint.PRESERVE_VERBATIM_PAYLOAD)
            if (risk == SahabGoalRisk.NON_IDEMPOTENT) add(SahabGoalConstraint.NO_AUTOMATIC_REPLAY)
            if (requiresClarification) add(SahabGoalConstraint.CLARIFICATION_REQUIRED)
        }

        return SahabGoalFrame(
            operations = operations,
            target = target,
            payload = payload,
            requestedOutcome = plan?.description ?: domain.name,
            requiresFreshContext = needsFreshContext,
            preservesVerbatimPayload = preservesVerbatimPayload,
            constraints = constraints,
            risk = risk,
            requirements = requirements,
            finalRequiredEvidence = requirements.lastOrNull()?.requiredEvidence
                ?: SahabRequiredEvidence.NONE,
            isComplete = !requiresClarification &&
                domain != SahabIntentDomain.UNKNOWN &&
                operations.none { it == SahabGoalOperation.UNKNOWN } &&
                (plan == null || (
                    graphValidation?.isValid == true &&
                        requirements.size == plan.actions.size
                    ))
        )
    }

    private fun requirementForStep(step: SahabTaskStep): SahabGoalRequirement {
        val action = step.action
        val target = when (action) {
            SahabTaskAction.OpenChatGPT -> "ChatGPT"
            is SahabTaskAction.OpenInstalledApp -> action.spokenName
            is SahabTaskAction.SearchInApp -> action.spokenName
            is SahabTaskAction.ClickScreenElement -> action.target
            is SahabTaskAction.OpenUrl -> action.label
            else -> null
        }
        val input = when (action) {
            is SahabTaskAction.TypeText -> action.text
            is SahabTaskAction.SearchInApp -> action.query
            is SahabTaskAction.SearchCurrentApp -> action.query
            is SahabTaskAction.OpenUrl -> action.url
            else -> null
        }
        val evidence = when (action) {
            SahabTaskAction.OpenChatGPT, is SahabTaskAction.OpenInstalledApp ->
                SahabRequiredEvidence.APP_IN_FOREGROUND
            is SahabTaskAction.SearchInApp, is SahabTaskAction.SearchCurrentApp ->
                SahabRequiredEvidence.SEARCH_RESULTS_VISIBLE
            is SahabTaskAction.TypeText -> SahabRequiredEvidence.TEXT_VISIBLE_IN_FIELD
            SahabTaskAction.SendMessage -> SahabRequiredEvidence.MESSAGE_VISIBLE_AFTER_SEND
            is SahabTaskAction.ClickScreenElement -> SahabRequiredEvidence.SCREEN_CHANGED
            is SahabTaskAction.OpenUrl -> SahabRequiredEvidence.EXTERNAL_PAGE_VISIBLE
        }
        val preconditions = when (action) {
            is SahabTaskAction.SearchInApp ->
                setOf(SahabRequiredEvidence.APP_IN_FOREGROUND)
            is SahabTaskAction.SearchCurrentApp, is SahabTaskAction.ClickScreenElement ->
                setOf(SahabRequiredEvidence.FRESH_SCREEN_CONTEXT)
            is SahabTaskAction.TypeText -> if (action.chatComposerOnly) {
                setOf(SahabRequiredEvidence.APP_IN_FOREGROUND)
            } else emptySet()
            SahabTaskAction.SendMessage ->
                setOf(SahabRequiredEvidence.TEXT_VISIBLE_IN_FIELD)
            else -> emptySet()
        }
        val risk = when (action) {
            SahabTaskAction.SendMessage -> SahabGoalRisk.NON_IDEMPOTENT
            is SahabTaskAction.SearchInApp,
            is SahabTaskAction.SearchCurrentApp,
            is SahabTaskAction.TypeText,
            is SahabTaskAction.ClickScreenElement -> SahabGoalRisk.CONTEXT_DEPENDENT
            else -> SahabGoalRisk.REVERSIBLE
        }
        return SahabGoalRequirement(
            stepId = step.id,
            operation = operationForAction(action),
            target = target,
            input = input,
            dependsOn = step.dependencies,
            preconditions = preconditions,
            requiredEvidence = evidence,
            risk = risk
        )
    }

    private fun operationForAction(action: SahabTaskAction): SahabGoalOperation = when (action) {
        SahabTaskAction.OpenChatGPT, is SahabTaskAction.OpenInstalledApp ->
            SahabGoalOperation.OPEN_APPLICATION
        is SahabTaskAction.OpenUrl -> SahabGoalOperation.OPEN_RESOURCE
        is SahabTaskAction.SearchInApp, is SahabTaskAction.SearchCurrentApp ->
            SahabGoalOperation.SEARCH
        is SahabTaskAction.TypeText -> SahabGoalOperation.ENTER_TEXT
        SahabTaskAction.SendMessage -> SahabGoalOperation.SEND
        is SahabTaskAction.ClickScreenElement -> SahabGoalOperation.INTERACT_WITH_SCREEN
    }

    private fun operationForDomain(
        domain: SahabIntentDomain,
        command: SahabCommand
    ): SahabGoalOperation = when (domain) {
        SahabIntentDomain.CHAT_ASSISTANT, SahabIntentDomain.APP_LAUNCH ->
            SahabGoalOperation.OPEN_APPLICATION
        SahabIntentDomain.APP_SEARCH, SahabIntentDomain.WEB_SEARCH ->
            if (command == SahabCommand.ReadAndSummarizeCurrentArticle) {
                SahabGoalOperation.SUMMARIZE
            } else SahabGoalOperation.SEARCH
        SahabIntentDomain.TEXT_ENTRY, SahabIntentDomain.DICTATION ->
            SahabGoalOperation.ENTER_TEXT
        SahabIntentDomain.TEXT_EDITING -> when (command) {
            SahabCommand.SendMessage -> SahabGoalOperation.SEND
            else -> SahabGoalOperation.EDIT_TEXT
        }
        SahabIntentDomain.SCREEN_REFERENCE, SahabIntentDomain.SCREEN_INTERACTION ->
            SahabGoalOperation.INTERACT_WITH_SCREEN
        SahabIntentDomain.SCREEN_READING -> SahabGoalOperation.READ
        SahabIntentDomain.NAVIGATION -> SahabGoalOperation.NAVIGATE
        SahabIntentDomain.DEVICE_CONTROL -> SahabGoalOperation.CONTROL_DEVICE
        SahabIntentDomain.MEDIA_CONTROL -> SahabGoalOperation.CONTROL_MEDIA
        SahabIntentDomain.CAMERA_OR_OCR -> SahabGoalOperation.CAPTURE_OR_ANALYZE
        SahabIntentDomain.CONTACT_ACTION -> SahabGoalOperation.CONTACT_ACTION
        SahabIntentDomain.SYSTEM_INFORMATION, SahabIntentDomain.ACADEMIC_QUERY ->
            SahabGoalOperation.QUERY_INFORMATION
        SahabIntentDomain.TASK_CONTROL -> if (
            command == SahabCommand.StopListening || command == SahabCommand.CancelTask
        ) SahabGoalOperation.STOP else SahabGoalOperation.MANAGE_ASSISTANT
        SahabIntentDomain.UNKNOWN -> SahabGoalOperation.UNKNOWN
    }

    private fun isNonIdempotent(command: SahabCommand): Boolean = when (command) {
        SahabCommand.SendMessage,
        is SahabCommand.CallContact,
        SahabCommand.DeletePreviousWord,
        SahabCommand.DeleteSelection,
        SahabCommand.DeleteAllText -> true
        else -> false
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
        is SahabCommand.FormatText -> SahabIntentDomain.TEXT_EDITING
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
        SahabCommand.ReadAndSummarizeCurrentArticle,
        is SahabCommand.SearchWeb -> SahabIntentDomain.WEB_SEARCH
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
