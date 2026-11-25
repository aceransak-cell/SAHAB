package com.sahab.assistant

import android.content.Context
import android.os.Handler

/**
 * Executes a bounded search in the currently active app without browser fallback.
 *
 * Search typing and submission are bound to one package and one Accessibility
 * editor snapshot. An accepted-but-unverified text mutation is never repeated.
 */
internal class VoiceCurrentAppSearch(
    private val context: Context,
    private val handler: Handler,
    private val taskState: TaskExecutionState,
    private val isCurrentTask: (Long) -> Boolean
) {

    fun search(
        query: String,
        generation: Long,
        retryBudget: Int,
        completion: (String, Boolean) -> Unit
    ) {
        val requestedPackage = SahabAccessibilityService.currentPackage().orEmpty()
        val expectedPackage = taskState.expectedPackage() ?: requestedPackage.also {
            if (it.isNotBlank()) taskState.bindExpectedPackage(it)
        }
        if (requestedPackage.isBlank()) {
            completion("لا يوجد تطبيق واضح في المقدمة لبدء البحث.", false)
            return
        }
        if (requestedPackage != expectedPackage) {
            completion("تغير التطبيق عن هدف المهمة؛ أوقفت البحث دون نقله إلى تطبيق آخر.", false)
            return
        }

        fun attempt(number: Int, searchFieldOpened: Boolean = false) {
            if (!isCurrentTask(generation)) return
            val modalState = SahabAccessibilityService.currentModalState()
            if (modalState.blocksAutomation) {
                completion(modalState.userMessage, false)
                return
            }
            if (number >= 5) {
                completion("لم أتعرف على زر البحث في التطبيق الحالي. لم أفتح المتصفح.", false)
                return
            }

            val targetPackage = SahabAccessibilityService.currentPackage().orEmpty()
            if (targetPackage != requestedPackage) {
                completion("تغير التطبيق أثناء البحث؛ أوقفت العملية ولم أنقلها إلى تطبيق آخر.", false)
                return
            }

            fun typeAndSubmit() {
                if (!isCurrentTask(generation)) return
                val transaction = SahabAccessibilityService.typeSearchTextTransaction(query, requestedPackage)
                if (transaction == null) {
                    completion("خدمة التفاعل غير متاحة؛ لم أنفذ البحث.", false)
                    return
                }
                if (!transaction.isVerifiedSuccess) {
                    val retryableBeforeMutation =
                        transaction.outcome == ActionOutcome.VERIFIED_FAILURE &&
                            transaction.reasonCode in setOf(
                                "SEARCH_FIELD_NOT_IDENTIFIED",
                                "SEARCH_FOCUS_REJECTED",
                                "NO_ACTIVE_WINDOW"
                            )
                    if (retryableBeforeMutation && taskState.retry(retryBudget)) {
                        taskState.waiting()
                        handler.postDelayed({ attempt(number + 1, searchFieldOpened = true) }, 500L)
                    } else {
                        val message = when (transaction.outcome) {
                            ActionOutcome.AMBIGUOUS ->
                                "وصل طلب الكتابة لكن تعذر التحقق من الحقل نفسه؛ أوقفت البحث دون إعادة الكتابة أو الإرسال."
                            ActionOutcome.VERIFIED_FAILURE ->
                                "لم أتمكن من تحديد خانة بحث آمنة (${transaction.reasonCode}). لم أنفذ البحث."
                            ActionOutcome.VERIFIED_SUCCESS -> "تم التحقق من عبارة البحث."
                            ActionOutcome.NOT_APPLICABLE -> "تعذر تحديد نتيجة إدخال البحث."
                        }
                        completion(message, false)
                    }
                    return
                }

                val searchTarget = transaction.target
                if (searchTarget == null) {
                    completion("تم إدخال النص لكن هوية حقل البحث غير متاحة؛ أوقفت التنفيذ دون إرسال.", false)
                    return
                }

                handler.postDelayed({
                    if (!isCurrentTask(generation)) return@postDelayed
                    if (SahabAccessibilityService.currentPackage() != targetPackage) {
                        completion("تغير التطبيق قبل تنفيذ البحث؛ لم أرسل عبارة البحث إلى تطبيق آخر.", false)
                        return@postDelayed
                    }
                    val resultsBeforeSubmit = SahabAccessibilityService.readInteractiveResults()
                    val submitted = SahabAccessibilityService.submitSearch(
                        expectedText = query,
                        expectedPackage = targetPackage,
                        expectedTarget = searchTarget
                    )
                    SahabDiagnostics.record(context, "CURRENT_APP_SEARCH", submitted)
                    if (!submitted) {
                        completion("كتبت عبارة البحث، لكن الحقل أو التطبيق تغيّر قبل الإرسال؛ لم أكرر العملية.", false)
                        return@postDelayed
                    }

                    handler.postDelayed({
                        if (!isCurrentTask(generation)) return@postDelayed
                        val samePackage = SahabAccessibilityService.currentPackage() == targetPackage
                        val visibleResults = if (samePackage) {
                            SahabAccessibilityService.readInteractiveResults()
                        } else {
                            emptyList()
                        }
                        val verified = samePackage &&
                            VoiceTaskActionVerifier.searchResultsVerified(
                                submitted = true,
                                beforeResults = resultsBeforeSubmit,
                                afterResults = visibleResults
                            )
                        val verification = VoiceTaskActionVerifier.classify(
                            actionAccepted = true,
                            postconditionVerified = if (verified) true else null,
                            evidenceFresh = samePackage,
                            evidenceSource = ActionEvidenceSource.SEARCH_RESULTS,
                            reasonCode = when {
                                verified -> "CURRENT_APP_SEARCH_RESULTS_VISIBLE"
                                !samePackage -> "CURRENT_APP_CHANGED_AFTER_SEARCH"
                                else -> "CURRENT_APP_SEARCH_RESULTS_NOT_CONFIRMED"
                            },
                            action = UniversalInteractionAction.SEARCH
                        )
                        completion(
                            when {
                                verification.isVerifiedSuccess -> "نفذت البحث داخل التطبيق الحالي وتعرفت على ${visibleResults.size} نتيجة جديدة ظاهرة."
                                !samePackage -> "تغير التطبيق بعد تنفيذ البحث؛ لم أعتبر النتائج دليلاً على نجاحه."
                                else -> "أرسلت البحث، لكن لم أتحقق من تغير النتائج عن القائمة السابقة. لن أكرر البحث تلقائياً."
                            },
                            verification.isVerifiedSuccess
                        )
                    }, 700L)
                }, 450L)
            }

            val searchOpened = searchFieldOpened ||
                SahabAccessibilityService.clickAnyScreenElement(
                    AppInteractionProfiles.searchLabels(targetPackage)
                )
            if (searchOpened) {
                handler.postDelayed({ typeAndSubmit() }, 550L)
            } else {
                typeAndSubmit()
            }
        }

        attempt(0)
    }
}
