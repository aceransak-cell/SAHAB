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
        val currentPackage = SahabAccessibilityService.currentPackage().orEmpty()
        val expectedPackage = taskState.expectedPackage() ?: currentPackage.also {
            if (it.isNotBlank()) taskState.bindExpectedPackage(it)
        }
        if (expectedPackage.isBlank() || currentPackage != expectedPackage) {
            // No search interaction was dispatched. This is a skipped action,
            // not evidence that the underlying search skill failed.
            finish("تغير التطبيق عن هدف المهمة؛ أوقفت البحث دون نقل الأمر إلى تطبيق آخر.", null)
            return
        }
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
                taskState.bindExpectedPackage(installed.packageName)
                fun typeAndSubmit() {
                    if (!isCurrentTask(generation)) return
                    val transaction = SahabAccessibilityService.typeSearchTextTransaction(action.query, installed.packageName)
                    if (transaction == null) {
                        finish("خدمة التفاعل غير متاحة؛ لم أنفذ البحث.", null)
                        return
                    }
                    if (!transaction.isVerifiedSuccess) {
                        val retryableBeforeMutation = transaction.outcome == ActionOutcome.VERIFIED_FAILURE &&
                            transaction.reasonCode in setOf(
                                "SEARCH_FIELD_NOT_IDENTIFIED",
                                "SEARCH_FOCUS_REJECTED",
                                "NO_ACTIVE_WINDOW"
                            )
                        if (retryableBeforeMutation &&
                            VoiceTaskRetryPolicy.allowRetry(taskState, retryBudget) &&
                            attempt < 4
                        ) {
                            taskState.waiting()
                            saveStatus("لم تظهر خانة بحث مؤكدة بعد؛ أنتظر ثم أعيد تحديدها دون كتابة.")
                            handler.postDelayed({ retrySearch(attempt + 1, searchFieldOpened = true) }, 500L)
                            return
                        }
                        val message = when (transaction.outcome) {
                            ActionOutcome.AMBIGUOUS ->
                                "تعذر تأكيد خانة البحث نفسها بعد محاولة الإدخال. أوقفت البحث دون إعادة الكتابة أو تنفيذ البحث."
                            ActionOutcome.VERIFIED_FAILURE ->
                                "لم أتمكن من تحديد خانة بحث آمنة (${transaction.reasonCode}). لم أكتب أو نفذ البحث."
                            ActionOutcome.VERIFIED_SUCCESS ->
                                "تم التحقق من عبارة البحث."
                            ActionOutcome.NOT_APPLICABLE ->
                                "تعذر تحديد نتيجة إدخال البحث."
                        }
                        finish(message, if (transaction.outcome == ActionOutcome.VERIFIED_FAILURE) false else null)
                        return
                    }

                    saveStatus("تحققت من عبارة البحث داخل الحقل نفسه. أبحث الآن عن إجراء تنفيذ البحث...")
                    handler.postDelayed({
                        if (!isCurrentTask(generation)) return@postDelayed
                        val searchTarget = transaction.target
                        if (searchTarget == null) {
                            finish("تحققت من نص البحث لكن لم أحتفظ بهوية الحقل نفسه؛ أوقفت التنفيذ دون إرسال.", null)
                            return@postDelayed
                        }
                        val resultsBeforeSubmit = SahabAccessibilityService.readInteractiveResults()
                        val submitted = SahabAccessibilityService.submitSearch(
                            expectedText = action.query,
                            expectedPackage = installed.packageName,
                            expectedTarget = searchTarget
                        )
                        SahabDiagnostics.record(context, "IN_APP_SEARCH", submitted)
                        if (!submitted) {
                            finish("كتبت عبارة البحث داخل ${opened.label}، لكن لم أتمكن من تنفيذ البحث. لم أكرر الإرسال.", false)
                            return@postDelayed
                        }
                        saveStatus("نفذت البحث داخل ${opened.label}. أنتظر تحديث النتائج للتحقق منها...")
                        handler.postDelayed({
                            if (!isCurrentTask(generation)) return@postDelayed
                            val samePackage = SahabAccessibilityService.currentPackage() == installed.packageName
                            val visibleResults = if (samePackage) {
                                SahabAccessibilityService.readInteractiveResults()
                            } else {
                                emptyList()
                            }
                            val resultsVerified = samePackage &&
                                VoiceTaskActionVerifier.searchResultsVerified(
                                    submitted = true,
                                    beforeResults = resultsBeforeSubmit,
                                    afterResults = visibleResults
                                )
                            val verification = VoiceTaskActionVerifier.classify(
                                actionAccepted = true,
                                postconditionVerified = if (resultsVerified) true else null,
                                evidenceFresh = samePackage,
                                evidenceSource = if (samePackage) {
                                    ActionEvidenceSource.SEARCH_RESULTS
                                } else {
                                    ActionEvidenceSource.NONE
                                },
                                reasonCode = when {
                                    resultsVerified -> "SEARCH_RESULTS_VISIBLE"
                                    !samePackage -> "SEARCH_APP_CHANGED_AFTER_SUBMIT"
                                    else -> "SEARCH_RESULTS_NOT_CONFIRMED"
                                },
                                action = UniversalInteractionAction.SEARCH
                            )
                            val resultMessage = when {
                                verification.isVerifiedSuccess ->
                                    "نفذت البحث داخل ${opened.label} وتعرفت على ${visibleResults.size} نتيجة ظاهرة."
                                !samePackage ->
                                    "تغير التطبيق بعد إرسال البحث؛ لم أعتبر نتائج التطبيق الآخر دليلاً على النجاح."
                                else ->
                                    "نفذت البحث داخل ${opened.label}، لكن لم أتحقق من ظهور نتائج قابلة للقراءة. لن أكرر البحث تلقائياً."
                            }
                            if (verification.isVerifiedSuccess) onVerifiedSuccess(resultMessage)
                            else finish(resultMessage, null)
                        }, 700L)
                    }, 450L)
                }
                val searchOpened = searchFieldOpened || SahabAccessibilityService.clickAnyScreenElement(
                    AppInteractionProfiles.searchLabels(installed.packageName)
                )
                if (searchOpened) {
                    handler.postDelayed({ typeAndSubmit() }, 650L)
                } else {
                    typeAndSubmit()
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
