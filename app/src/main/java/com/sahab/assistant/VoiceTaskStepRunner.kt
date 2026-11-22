package com.sahab.assistant

import android.content.Context

/**
 * Prepares a single planned step: duplicate-action protection, in-memory
 * checkpointing, and the privacy-minimized durable progress marker.
 *
 * Action dispatch remains in VoiceTaskPlanExecutor, preserving its existing
 * action order and asynchronous callback flow.
 */
internal class VoiceTaskStepRunner(
    private val context: Context,
    private val taskState: TaskExecutionState
) {
    fun prepare(
        plan: SahabTaskPlan,
        index: Int,
        guardedActionSteps: MutableSet<Int>,
        finish: (String, Boolean?) -> Unit
    ): Boolean {
        val action = plan.actions[index]
        if (action !is SahabTaskAction.SendMessage && guardedActionSteps.add(index)) {
            val packageName = SahabAccessibilityService.currentPackage().orEmpty()
            val actionKey = when (action) {
                SahabTaskAction.OpenChatGPT -> "TASK_OPEN_CHATGPT"
                is SahabTaskAction.OpenInstalledApp -> "TASK_OPEN_APP|$packageName|${action.spokenName}"
                is SahabTaskAction.ClickScreenElement -> "TASK_CLICK_ELEMENT|$packageName|${action.target}"
                is SahabTaskAction.SearchInApp -> "TASK_SEARCH_APP|$packageName|${action.spokenName}|${action.query}"
                is SahabTaskAction.SearchCurrentApp -> "TASK_SEARCH_CURRENT|$packageName|${action.query}"
                is SahabTaskAction.OpenUrl -> "TASK_OPEN_URL|$packageName|${action.url}"
                is SahabTaskAction.TypeText -> "TASK_TYPE_TEXT|$packageName|${action.chatComposerOnly}|${action.text}"
                SahabTaskAction.SendMessage -> "TASK_SEND"
            }
            if (!RecentActionGuard.allow(actionKey)) {
                SahabDiagnostics.record(context, "TASK_DUPLICATE_ACTION_BLOCKED")
                finish("تجاهلت تكرار خطوة من المهمة خلال لحظات قليلة لحماية التطبيق المفتوح.", null)
                return false
            }
        }
        val checkpointSaved = TaskCheckpointStore.update(
            context,
            index + 1,
            plan.actions.size,
            SahabAccessibilityService.currentPackage()
        )
        if (!checkpointSaved) {
            SahabDiagnostics.record(context, "TASK_CHECKPOINT_UPDATE_FAILED")
            finish("تعذر حفظ تقدم المهمة بأمان؛ أوقفت تنفيذ الخطوة التالية.", null)
            return false
        }
        taskState.checkpoint(index + 1)
        return true
    }
}
