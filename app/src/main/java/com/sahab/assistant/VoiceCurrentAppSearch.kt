package com.sahab.assistant

import android.content.Context
import android.os.Handler

/**
 * Executes a bounded search in the currently active app without browser fallback.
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

            fun typeAndSubmit(alreadyTyped: Boolean = false) {
                if (!isCurrentTask(generation)) return
                val typed = alreadyTyped || SahabAccessibilityService.typeSearchText(query)
                if (!typed) {
                    if (!taskState.retry(retryBudget)) {
                        completion("بلغ البحث حد إعادة المحاولة الآمن.", false)
                        return
                    }
                    taskState.waiting()
                    handler.postDelayed({ attempt(number + 1, searchFieldOpened = true) }, 500L)
                    return
                }

                handler.postDelayed({
                    if (!isCurrentTask(generation)) return@postDelayed
                    val submitted = SahabAccessibilityService.submitSearch()
                    SahabDiagnostics.record(context, "CURRENT_APP_SEARCH", submitted)
                    val visibleResults =
                        if (submitted) SahabAccessibilityService.readInteractiveResults() else emptyList()
                    val verified = submitted && visibleResults.isNotEmpty()
                    completion(
                        when {
                            !submitted -> "كتبت عبارة البحث، لكن تعذر تنفيذ البحث تلقائياً."
                            verified -> "نفذت البحث داخل التطبيق الحالي وتعرفت على ${visibleResults.size} نتيجة ظاهرة."
                            else -> "أرسلت البحث، لكن لم أتحقق من ظهور نتائج قابلة للقراءة."
                        },
                        verified
                    )
                }, 450L)
            }

            val currentPackage = SahabAccessibilityService.currentPackage().orEmpty()
            val opened = searchFieldOpened || SahabAccessibilityService.clickAnyScreenElement(
                AppInteractionProfiles.searchLabels(currentPackage)
            )
            if (opened) {
                handler.postDelayed({ typeAndSubmit() }, 550L)
            } else if (SahabAccessibilityService.typeSearchText(query)) {
                typeAndSubmit(true)
            } else if (taskState.retry(retryBudget)) {
                taskState.waiting()
                handler.postDelayed({ attempt(number + 1) }, 600L)
            } else {
                completion("بلغ البحث حد إعادة المحاولة الآمن.", false)
            }
        }

        attempt(0)
    }
}
