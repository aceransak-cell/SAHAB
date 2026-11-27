package com.sahab.assistant

import android.content.Context

/**
 * Owns task startup, learning context, durable checkpoint initialization,
 * and the single terminal transition for a planned task.
 */
internal class VoiceTaskLifecycleManager(
    private val context: Context,
    private val taskState: TaskExecutionState,
    private val isCurrentTask: (Long) -> Boolean,
    private val nextTaskGeneration: () -> Long,
    private val saveStatus: (String) -> Unit
) {
    data class Session(
        val generation: Long,
        val learningSkillId: String,
        val learningSteps: List<String>,
        val adaptiveRetryBudget: Int,
        val learningPackage: String,
        val startingScreenFingerprint: String
    )

    fun begin(plan: SahabTaskPlan): Session? {
        if (!taskState.start(plan.actions.size)) return null
        // Resolve a prior process interruption only after this call owns the
        // in-memory task slot. A rejected concurrent start must not rewrite the
        // journal belonging to the currently running task.
        val recoveredAction = TaskActionJournal.recoverInterrupted(context)
        if (recoveredAction?.state == TaskActionJournal.State.UNKNOWN) {
            SahabDiagnostics.record(context, "TASK_ACTION_RECOVERED_UNKNOWN")
        }
        val checkpointSaved = TaskCheckpointStore.begin(
            context,
            plan.actions.size,
            SahabAccessibilityService.currentPackage()
        )
        if (!checkpointSaved) {
            taskState.cancel()
            saveStatus("تعذر حفظ نقطة استعادة المهمة؛ لم أبدأ تنفيذ أي خطوة.")
            SahabDiagnostics.record(context, "TASK_CHECKPOINT_START_FAILED")
            return null
        }
        val generation = nextTaskGeneration()
        val learningSkillId = SkillMemory.skillId(plan.actions)
        val learningSteps = plan.actions.mapNotNull(::learningStepId)
        val learningPackage = SahabAccessibilityService.currentPackage().orEmpty()
        val startingScreenFingerprint =
            ScreenContextMemory.currentSignature(context).orEmpty()
        val now = System.currentTimeMillis()
        val hasAppScreenContext =
            learningPackage.matches(Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")) &&
                learningPackage != context.applicationContext.packageName &&
                startingScreenFingerprint.matches(Regex("^[a-f0-9]{64}$"))
        val appScopedRetryBudget = if (hasAppScreenContext) {
            NavigationKnowledgeStore.retryBudget(
                context,
                learningPackage,
                learningSkillId,
                startingScreenFingerprint,
                now
            )
        } else {
            null
        }
        val priorOutcome = if (hasAppScreenContext) null else {
            SkillMemory.outcomes(context)
                .firstOrNull { it.skillId == learningSkillId }
                ?.takeIf { SkillLearningPolicy.isEvidenceFresh(it.updatedAt, now) }
        }
        // When an app/screen-scoped recipe is available, do not borrow an
        // aggregate result from another app. Unknown app evidence starts neutral.
        val aggregateRetryBudget = SkillLearningPolicy.retryBudget(
            priorOutcome?.successes ?: 0,
            priorOutcome?.failures ?: 0
        )
        val adaptiveRetryBudget = TaskRetryBudgetPolicy.select(
            hasAppScreenContext = hasAppScreenContext,
            appScopedRetryBudget = appScopedRetryBudget,
            aggregateRetryBudget = aggregateRetryBudget
        )
        SahabDiagnostics.record(context, "TASK_STARTED")
        saveStatus("فهمت المهمة. أنفذ خطواتها الآن.")
        return Session(
            generation,
            learningSkillId,
            learningSteps,
            adaptiveRetryBudget,
            learningPackage,
            startingScreenFingerprint
        )
    }

    fun finish(
        session: Session,
        message: String,
        succeeded: Boolean? = null,
        allowAppScopedRecipe: Boolean = true
    ) {
        if (!isCurrentTask(session.generation)) return
        taskState.complete()
        val checkpointCleared = TaskCheckpointStore.clear(context)
        if (!checkpointCleared) {
            SahabDiagnostics.record(context, "TASK_CHECKPOINT_CLEAR_FAILED")
        }
        // Only explicit verified outcomes train a skill. Cancellation,
        // ambiguity, missing permissions and unattempted steps are unknown,
        // not evidence that the underlying skill itself failed.
        if (succeeded != null) {
            SkillMemory.recordOutcome(context, session.learningSkillId, succeeded)

            // A recipe is app-scoped only when the executor confirms that
            // every observed step boundary and the terminal state stayed in the
            // starting foreground package, with a structural (text-free)
            // fingerprint available before execution. Cross-app tasks remain in
            // aggregate skill memory until per-app step evidence exists.
            val finalPackage = SahabAccessibilityService.currentPackage().orEmpty()
            if (
                allowAppScopedRecipe &&
                session.learningPackage.isNotBlank() &&
                session.learningPackage == finalPackage &&
                session.startingScreenFingerprint.isNotBlank() &&
                session.learningSteps.isNotEmpty()
            ) {
                val stored = NavigationKnowledgeStore.recordOutcome(
                    context = context,
                    packageName = session.learningPackage,
                    skillId = session.learningSkillId,
                    steps = session.learningSteps,
                    screenFingerprint = session.startingScreenFingerprint,
                    succeeded = succeeded
                )
                if (stored) {
                    SahabDiagnostics.record(context, "NAVIGATION_RECIPE_OUTCOME_STORED", succeeded)
                }
            }
        }
        SahabDiagnostics.record(context, "TASK_FINISHED", succeeded)
        saveStatus(
            if (checkpointCleared) message
            else "$message تعذر مسح سجل الانقطاع؛ قد يظهر تنبيه استعادة عند التشغيل التالي، دون إعادة تنفيذ تلقائية."
        )
    }

    private fun learningStepId(action: SahabTaskAction): String? = when (action) {
        SahabTaskAction.OpenChatGPT,
        is SahabTaskAction.OpenInstalledApp -> "open_app"
        is SahabTaskAction.TypeText -> "type_text"
        SahabTaskAction.SendMessage -> "send_message"
        is SahabTaskAction.ClickScreenElement -> "tap_ui_element"
        is SahabTaskAction.SearchInApp,
        is SahabTaskAction.SearchCurrentApp -> "search_content"
        is SahabTaskAction.OpenUrl -> null
    }
}
