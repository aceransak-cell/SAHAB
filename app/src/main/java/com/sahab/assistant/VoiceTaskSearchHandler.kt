package com.sahab.assistant

import android.content.Context
import android.os.Handler

/**
 * Owns planned in-app search interactions, including field discovery,
 * bounded waiting, submission, and result evidence collection.
 */
internal class VoiceTaskSearchHandler(
    private val context: Context,
    private val handler: Handler,
    private val taskState: TaskExecutionState,
    private val isCurrentTask: (Long) -> Boolean,
    private val searchCurrentApp: (String, Long, Int, (String, Boolean) -> Unit) -> Unit,
    private val saveStatus: (String) -> Unit
) {
    fun executeCurrentAppSearch(
        query: String,
        generation: Long,
        retryBudget: Int,
        onVerifiedSuccess: (String) -> Unit,
        finish: (String, Boolean?) -> Unit
    ) {
        SahabDiagnostics.record(context, "CURRENT_APP_SEARCH")
        searchCurrentApp(query, generation, retryBudget) { message, verified ->
            if (verified) onVerifiedSuccess(message) else finish(message, false)
        }
    }

    fun executeInAppSearch(
        action: SahabTaskAction.SearchInApp,
        generation: Long,
        retryBudget: Int,
        onVerifiedSuccess: (String) -> Unit,
        finish: (String, Boolean?) -> Unit
    ) {
        val matches = AppCatalog.findMatches(context, action.spokenName)
        val installed = matches.singleOrNull()
        val alreadyForeground = installed?.let {
            !ForegroundAppLaunchPolicy.shouldLaunch(
                SahabAccessibilityService.isPackageForeground(it.packageName)
            )
        } == true
        val opened = if (installed == null) {
            null
        } else if (ForegroundAppLaunchPolicy.shouldLaunch(
                SahabAccessibilityService.isPackageForeground(installed.packageName)
            )
        ) {
            AppCatalog.launch(context, action.spokenName)
        } else {
            installed
        }
        if (installed == null && matches.size > 1) {
            finish("وجدت أكثر من تطبيق مطابق: ${matches.take(5).joinToString("، ") { it.label }}. اختر التطبيق من زر التطبيقات المثبتة ثم أعد أمر البحث.", null)
        } else if (installed == null) {
            finish("تطبيق ${action.spokenName} غير مثبت. لم أستخدم المتصفح.", null)
        } else if (opened == null) {
            finish("وجدت ${installed.label} لكنه تعذر تشغيله. لم أستخدم المتصفح.", null)
        } else {
            saveStatus(
                if (alreadyForeground) {
                    "تطبيق ${opened.label} مفتوح بالفعل في المقدمة. أبدأ البحث دون إعادة تشغيله..."
                } else {
                    "أرسلت طلب فتح ${opened.label}. أتحقق من ظهور التطبيق..."
                }
            )
            fun retrySearch(attempt: Int, searchFieldOpened: Boolean = false) {
                if (!isCurrentTask(generation)) return
                val modalState = SahabAccessibilityService.currentModalState()
                if (modalState.blocksAutomation) {
                    finish(modalState.userMessage, null)
                    return
                }
                if (attempt >= 5) {
                    finish("فتحت ${opened.label} لكن لم أتعرف على واجهة البحث. لم أفتح المتصفح.", null)
                    return
                }
                if (!SahabAccessibilityService.isPackageForeground(installed.packageName)) {
                    if (VoiceTaskRetryPolicy.allowRetry(taskState, retryBudget)) {
                        taskState.waiting()
                        saveStatus("أنتظر ظهور ${opened.label} في المقدمة قبل التفاعل معه...")
                        handler.postDelayed({ retrySearch(attempt + 1, searchFieldOpened) }, 650L)
                    } else {
                        finish("لم أتحقق من ظهور ${opened.label} في المقدمة؛ أوقفت البحث لحماية التطبيق المفتوح.", null)
                    }
                    return
                }
                fun typeAndSubmit(alreadyTyped: Boolean = false) {
                    if (!isCurrentTask(generation)) return
                    val typed = alreadyTyped || SahabAccessibilityService.typeSearchText(action.query)
                    if (!typed) {
                        if (!VoiceTaskRetryPolicy.allowRetry(taskState, retryBudget)) {
                            finish("بلغت المهمة حد إعادة المحاولة الآمن.", null)
                            return
                        }
                        taskState.waiting()
                        handler.postDelayed({ retrySearch(attempt + 1, searchFieldOpened = true) }, 500L)
                        return
                    }
                    saveStatus("كتبت عبارة البحث داخل ${opened.label}. أبحث عن زر تنفيذ البحث...")
                    handler.postDelayed({
                        if (!isCurrentTask(generation)) return@postDelayed
                        val submitted = SahabAccessibilityService.submitSearch()
                        SahabDiagnostics.record(context, "IN_APP_SEARCH", submitted)
                        val visibleResults = if (submitted) SahabAccessibilityService.readInteractiveResults() else emptyList()
                        val resultsVerified = VoiceTaskActionVerifier.searchResultsVerified(submitted, visibleResults.size)
                        val verification = VoiceTaskActionVerifier.classify(
                            actionAccepted = submitted,
                            postconditionVerified = if (resultsVerified) true else null,
                            evidenceFresh = submitted,
                            evidenceSource = ActionEvidenceSource.SEARCH_RESULTS,
                            reasonCode = when {
                                !submitted -> "SEARCH_SUBMISSION_REJECTED"
                                resultsVerified -> "SEARCH_RESULTS_VISIBLE"
                                else -> "SEARCH_RESULTS_NOT_CONFIRMED"
                            }
                        )
                        val resultMessage = when (verification.outcome) {
                            ActionOutcome.VERIFIED_FAILURE ->
                                "كتبت عبارة البحث داخل ${opened.label}، لكن لم أجد زر تنفيذ البحث. راجع الحقل واضغط بحث."
                            ActionOutcome.VERIFIED_SUCCESS ->
                                "نفذت البحث داخل ${opened.label} وتعرفت على ${visibleResults.size} نتيجة ظاهرة."
                            ActionOutcome.AMBIGUOUS ->
                                "أرسلت البحث داخل ${opened.label}، لكن لم أتحقق من ظهور نتائج قابلة للقراءة."
                            ActionOutcome.NOT_APPLICABLE -> "تعذر تحديد نتيجة البحث."
                        }
                        when (verification.outcome) {
                            ActionOutcome.VERIFIED_SUCCESS -> onVerifiedSuccess(resultMessage)
                            ActionOutcome.VERIFIED_FAILURE -> finish(resultMessage, false)
                            ActionOutcome.AMBIGUOUS, ActionOutcome.NOT_APPLICABLE ->
                                finish(resultMessage, null)
                        }
                    }, 450L)
                }
                val searchOpened = searchFieldOpened || SahabAccessibilityService.clickAnyScreenElement(
                    AppInteractionProfiles.searchLabels(installed.packageName)
                )
                if (searchOpened) {
                    handler.postDelayed({ typeAndSubmit() }, 650L)
                } else if (SahabAccessibilityService.typeSearchText(action.query)) {
                    typeAndSubmit(true)
                } else if (VoiceTaskRetryPolicy.allowRetry(taskState, retryBudget)) {
                    taskState.waiting()
                    handler.postDelayed({ retrySearch(attempt + 1) }, 650L)
                } else {
                    finish("بلغت المهمة حد إعادة المحاولة الآمن.", null)
                }
            }
            handler.postDelayed({
                if (!isCurrentTask(generation)) return@postDelayed
                if (SahabAccessibilityService.isPackageForeground(installed.packageName)) retrySearch(0)
                else finish("لم أتحقق من ظهور ${installed.label} في المقدمة؛ أوقفت البحث ولم أفتح المتصفح.", null)
            }, 1200L)
        }
    }
}
