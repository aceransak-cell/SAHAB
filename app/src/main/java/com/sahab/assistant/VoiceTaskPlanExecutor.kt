package com.sahab.assistant

import android.content.Context
import android.os.Handler

/**
 * Runs a planned multi-step task with bounded retries, checkpoints, duplicate
 * action guards, and evidence-based learning outcomes.
 */
internal class VoiceTaskPlanExecutor(
    private val context: Context,
    private val handler: Handler,
    private val taskState: TaskExecutionState,
    private val isServiceActive: () -> Boolean,
    private val isCurrentTask: (Long) -> Boolean,
    private val nextTaskGeneration: () -> Long,
    private val saveStatus: (String) -> Unit,
    private val executeCommand: (SahabCommand, String) -> Unit,
    private val searchCurrentApp: (String, Long, Int, (String, Boolean) -> Unit) -> Unit,
    private val openWebUrl: (String) -> Boolean
) {

    fun execute(plan: SahabTaskPlan) {
        val orderedActions = plan.orderedActionsOrNull()
        if (orderedActions == null) {
            SahabDiagnostics.record(context, "TASK_GRAPH_REJECTED")
            saveStatus("لم أنفذ المهمة لأن مخطط اعتماديات خطواتها غير صالح أو متناقض.")
            return
        }
        val executionPlan = plan.copy(
            actions = orderedActions,
            graph = SahabTaskGraph.linear(orderedActions)
        )
        val lifecycle = VoiceTaskLifecycleManager(
            context,
            taskState,
            isCurrentTask,
            nextTaskGeneration,
            saveStatus
        )
        val session = lifecycle.begin(executionPlan) ?: return
        val generation = session.generation
        val adaptiveRetryBudget = session.adaptiveRetryBudget
        val guardedActionSteps = mutableSetOf<Int>()
        val stepRunner = VoiceTaskStepRunner(context, taskState)

        // Record every foreground package seen at a step boundary. A task
        // that leaves an app and later returns must not train a single-app recipe.
        val observedPackages = linkedSetOf<String>()
        if (session.learningPackage.isNotBlank()) {
            observedPackages.add(session.learningPackage)
        }

        fun finish(message: String, succeeded: Boolean? = null) {
            val finalPackage = SahabAccessibilityService.currentPackage().orEmpty()
            val allowAppScopedRecipe = NavigationRecipePolicy.isSingleAppSession(
                startPackage = session.learningPackage,
                observedPackages = observedPackages,
                finalPackage = finalPackage
            )
            lifecycle.finish(session, message, succeeded, allowAppScopedRecipe)
        }

        val searchHandler = VoiceTaskSearchHandler(
            context,
            handler,
            taskState,
            isCurrentTask,
            searchCurrentApp,
            saveStatus
        )

        val textInputHandler = VoiceTaskTextInputHandler(
            context,
            handler,
            taskState,
            isCurrentTask,
            saveStatus
        )

        val actionExecutor = VoiceTaskActionExecutor(
            context,
            handler,
            taskState,
            isCurrentTask,
            saveStatus,
            openWebUrl
        )

        fun runStep(index: Int) {
            // A delayed callback from an older generation must be a no-op.
            // In particular, never resume or cancel TaskExecutionState before
            // proving that this callback still owns the active task.
            if (!isCurrentTask(generation)) return
            // Preserve an unknown observation as an empty sentinel. Dropping
            // it would make an app transition look single-app by accident.
            val foregroundPackage = SahabAccessibilityService.currentPackage().orEmpty()
            observedPackages.add(foregroundPackage)
            if (!isServiceActive()) {
                finish("توقفت المهمة لأن الاستماع لم يعد نشطاً.")
                return
            }
            taskState.resumed()
            val modalState = SahabAccessibilityService.currentModalState()
            if (modalState.blocksAutomation) {
                finish(modalState.userMessage)
                return
            }
            if (index >= orderedActions.size) {
                finish("انتهيت من تنفيذ خطوات المهمة.", true)
                return
            }
            val action = orderedActions[index]
            if (!stepRunner.prepare(action, index, orderedActions.size, guardedActionSteps, ::finish)) return
            if (actionExecutor.execute(
                    action,
                    index,
                    orderedActions.size,
                    generation,
                    { nextIndex -> runStep(nextIndex) },
                    ::finish
                )
            ) return

            when (action) {
                is SahabTaskAction.SearchCurrentApp -> {
                    searchHandler.executeCurrentAppSearch(
                        action.query,
                        generation,
                        adaptiveRetryBudget,
                        { message ->
                            if (index + 1 < orderedActions.size) {
                                saveStatus("$message أتابع المصدر أو الخطوة التالية...")
                                runStep(index + 1)
                            } else {
                                finish(message, true)
                            }
                        },
                        ::finish
                    )
                }
                is SahabTaskAction.SearchInApp -> {
                    searchHandler.executeInAppSearch(
                        action,
                        generation,
                        adaptiveRetryBudget,
                        { message ->
                            if (index + 1 < orderedActions.size) {
                                saveStatus("$message أتابع المصدر أو الخطوة التالية...")
                                runStep(index + 1)
                            } else {
                                finish(message, true)
                            }
                        },
                        ::finish
                    )
                }
                is SahabTaskAction.TypeText -> {
                    textInputHandler.executeTypeText(
                        action,
                        index,
                        generation,
                        adaptiveRetryBudget,
                        { nextIndex -> runStep(nextIndex) },
                        ::finish
                    )
                }
                SahabTaskAction.SendMessage -> {
                    textInputHandler.executeSendMessage(generation, index, ::finish)
                }
                else -> Unit
            }
        }
        runStep(0)
    }

}
