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
        val adaptiveRetryBudget: Int
    )

    fun begin(plan: SahabTaskPlan): Session? {
        if (!taskState.start(plan.actions.size)) return null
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
        val now = System.currentTimeMillis()
        val priorOutcome = SkillMemory.outcomes(context)
            .firstOrNull { it.skillId == learningSkillId }
            ?.takeIf { SkillLearningPolicy.isEvidenceFresh(it.updatedAt, now) }
        val adaptiveRetryBudget = SkillLearningPolicy.retryBudget(
            priorOutcome?.successes ?: 0,
            priorOutcome?.failures ?: 0
        )
        SahabDiagnostics.record(context, "TASK_STARTED")
        saveStatus("فهمت المهمة. أنفذ خطواتها الآن.")
        return Session(generation, learningSkillId, adaptiveRetryBudget)
    }

    fun finish(session: Session, message: String, succeeded: Boolean? = null) {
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
        }
        SahabDiagnostics.record(context, "TASK_FINISHED", succeeded)
        saveStatus(
            if (checkpointCleared) message
            else "$message تعذر مسح سجل الانقطاع؛ قد يظهر تنبيه استعادة عند التشغيل التالي، دون إعادة تنفيذ تلقائية."
        )
    }
}
