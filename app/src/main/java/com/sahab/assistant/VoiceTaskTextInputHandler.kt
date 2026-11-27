package com.sahab.assistant

import android.content.Context
import android.os.Handler

/**
 * Owns text entry and irreversible message submission for a single task run.
 * The exact typed text and package are retained only in this in-memory handler
 * so a later SendMessage step can be constrained to that exact field value.
 */
internal class VoiceTaskTextInputHandler(
    private val context: Context,
    private val handler: Handler,
    private val taskState: TaskExecutionState,
    private val isCurrentTask: (Long) -> Boolean,
    private val saveStatus: (String) -> Unit
) {
    private var lastTypedText = ""
    private var lastTypedPackage = ""
    private var fieldAttempts = 0
    private val sendAttemptGate = OneShotSendAttemptGate()

    fun executeTypeText(
        action: SahabTaskAction.TypeText,
        index: Int,
        generation: Long,
        retryBudget: Int,
        runStep: (Int) -> Unit,
        finish: (String, Boolean?) -> Unit
    ) {
        val posted = handler.post {
            if (!isCurrentTask(generation)) return@post
            val currentPackage = SahabAccessibilityService.currentPackage().orEmpty()
            val expectedPackage = taskState.expectedPackage() ?: currentPackage.also {
                if (it.isNotBlank()) taskState.bindExpectedPackage(it)
            }
            if (expectedPackage.isBlank() || currentPackage != expectedPackage) {
                finish("تغير التطبيق عن هدف المهمة أو لا يوجد تطبيق واضح في المقدمة؛ أوقفت الكتابة دون تعديل أي حقل.", null)
                return@post
            }
            if (action.chatComposerOnly && expectedPackage != "com.openai.chatgpt") {
                finish("حقل ChatGPT لا يمكن استخدامه لأن التطبيق المطلوب ليس في المقدمة.", null)
                return@post
            }
            val transaction = if (action.chatComposerOnly) {
                SahabAccessibilityService.typeIntoMessageFieldTransaction(action.text, expectedPackage)
            } else {
                SahabAccessibilityService.typeTextTransaction(action.text, expectedPackage)
            }
            if (transaction == null) {
                finish("تعذر بدء معاملة الكتابة؛ لم أرسل شيئاً.", null)
                return@post
            }
            if (!transaction.isVerifiedSuccess) {
                val message = when (transaction.outcome) {
                    ActionOutcome.AMBIGUOUS ->
                        "وصل طلب الكتابة لكن تعذر تأكيد الحقل نفسه والنتيجة. أوقفت المهمة دون إعادة المحاولة أو الإرسال."
                    ActionOutcome.VERIFIED_FAILURE ->
                        "لم تنجح الكتابة الآمنة (${transaction.reasonCode}). لم أكرر العملية ولم أرسل شيئاً."
                    ActionOutcome.VERIFIED_SUCCESS ->
                        "تم التحقق من الكتابة."
                    ActionOutcome.NOT_APPLICABLE ->
                        "عملية الكتابة غير قابلة للتطبيق على الحقل الحالي. لم أرسل أي شيء."
                }
                finish(message, VoiceTaskActionVerifier.learningOutcome(transaction.outcome))
                return@post
            }
            fieldAttempts = 0
            lastTypedText = action.text
            lastTypedPackage = transaction.target?.packageName.orEmpty()
            sendAttemptGate.armAfterVerifiedWrite()
            saveStatus("تأكدت من الكتابة على الحقل نفسه. أتابع الخطوة التالية...")
            if (isCurrentTask(generation)) runStep(index + 1)
            return@post
        }
        if (!posted) {
            finish("تعذر جدولة عملية الكتابة؛ لم يتم تنفيذها أو إرسال أي شيء.", null)
        }
    }

    fun executeSendMessage(
        generation: Long,
        stepIndex: Int,
        finish: (String, Boolean?) -> Unit
    ) {
        // A delayed step from a cancelled/replaced task must never reach an irreversible action.
        if (!isCurrentTask(generation)) return

        // A task may send only the exact text it typed in the same app.
        // If the user navigated elsewhere or the field changed, stop.
        val targetPackage = SahabAccessibilityService.currentPackage().orEmpty()
        val focusedText = SahabAccessibilityService.readFocusedFieldText().orEmpty()
        if (!VoiceTaskActionVerifier.canSendTypedMessage(
                lastTypedText,
                lastTypedPackage,
                targetPackage,
                focusedText
            )
        ) {
            finish("لم أرسل شيئاً؛ لم أتحقق من أن النص الحالي هو النص الذي كتبته هذه المهمة في التطبيق نفسه.", null)
            return
        }

        // Consume this task's send permission before any irreversible dispatch.
        // Rejected or ambiguous results do not re-arm it; a verified new write is
        // required before this task may attempt another Send.
        if (!sendAttemptGate.tryConsume()) {
            finish("أوقفت محاولة الإرسال الثانية لهذه المهمة؛ لا أعيد إرسال رسالة قد تكون وصلت بالفعل.", null)
            return
        }

        // Cross-task duplicate guard remains an additional protection layer.
        val sendKey = "SEND|$targetPackage|$focusedText"
        if (!RecentActionGuard.allow(sendKey)) {
            finish("تجاهلت محاولة إرسال مكررة خلال ثوانٍ قليلة لحماية المحادثة.", null)
            return
        }
        val journalId = TaskActionJournal.prepareSend(
            context,
            targetPackage,
            stepIndex
        )
        if (journalId == null) {
            finish("تعذر حفظ سجل الإجراء الآمن؛ لم أرسل الرسالة.", null)
            return
        }
        if (!isCurrentTask(generation)) {
            TaskActionJournal.markFailed(context, journalId)
            return
        }
        if (!TaskActionJournal.markDispatched(
                context,
                journalId
            )
        ) {
            TaskActionJournal.markFailed(context, journalId)
            finish("تعذر تثبيت حالة الإرسال قبل التنفيذ؛ لم أرسل الرسالة.", null)
            return
        }

        val textToVerify = focusedText
        val beforePackage = SahabAccessibilityService.currentPackage()
        val beforeGeneration = SahabAccessibilityService.currentInteractionGeneration()
        val beforeSignature = SahabAccessibilityService.currentScreenSignature()
        val textVisibleBefore = SahabAccessibilityService.screenContainsText(textToVerify)
        // Re-check ownership immediately before the one-shot Send dispatch.
        // If ownership was lost before invoking Android, the action is known
        // not to have been sent, so close the journal as FAILED rather than
        // leaving a false in-flight marker.
        if (!isCurrentTask(generation)) {
            TaskActionJournal.markFailed(context, journalId)
            return
        }
        val dispatch = SahabAccessibilityService.sendMessageResult(targetPackage, focusedText)
        if (!dispatch.actionAccepted) {
            TaskActionJournal.markFailed(context, journalId)
            finish("تعذر تنفيذ طلب الإرسال (${dispatch.reasonCode})؛ أوقفت المهمة ولم أكرر المحاولة.", false)
            return
        }

        // Dispatch acceptance is never treated as completion. Observe the
        // target app repeatedly and require a stable, same-package UI result.
        saveStatus("قبل التطبيق طلب الإرسال. أتحقق من ظهور الرسالة في واجهة المحادثة...")
        val deadline = android.os.SystemClock.uptimeMillis() + 3_000L
        var progress = AccessibilityPostconditionProgress(0, null)
        var finished = false
        val poll = object : Runnable {
            override fun run() {
                if (finished) return
                if (!isCurrentTask(generation)) {
                    TaskActionJournal.markUnknown(context, journalId)
                    finished = true
                    return
                }
                val afterPackage = SahabAccessibilityService.currentPackage()
                val afterGeneration = SahabAccessibilityService.currentInteractionGeneration()
                val afterSignature = SahabAccessibilityService.currentScreenSignature()
                val samePackage = afterPackage == targetPackage
                val textVisibleAfter = samePackage &&
                    SahabAccessibilityService.screenContainsText(textToVerify)
                val composerAfterSend = if (samePackage) {
                    SahabAccessibilityService.readFocusedFieldText()
                } else null
                // A missing editor is not evidence that the composer cleared.
                val composerCleared = composerAfterSend != null && composerAfterSend.isBlank()
                val postcondition = beforePackage == targetPackage &&
                    samePackage &&
                    afterGeneration != beforeGeneration &&
                    VoiceTaskActionVerifier.messageSendVerified(
                        beforeSignature = beforeSignature,
                        afterSignature = afterSignature,
                        textToVerify = textToVerify,
                        textAppearedOnScreen = textVisibleAfter,
                        composerCleared = composerCleared,
                        textAlreadyVisibleBefore = textVisibleBefore
                    )
                progress = AccessibilityPostconditionWaitPolicy.advance(
                    progress,
                    AccessibilityPostconditionSample(
                        packageName = afterPackage,
                        screenSignature = afterSignature,
                        generation = afterGeneration,
                        conditionMet = postcondition
                    )
                )
                if (AccessibilityPostconditionWaitPolicy.isReady(progress, 2)) {
                    finished = true
                    val verification = VoiceTaskActionVerifier.classify(
                        actionAccepted = true,
                        postconditionVerified = true,
                        evidenceFresh = true,
                        evidenceSource = ActionEvidenceSource.VISIBLE_SCREEN_TEXT,
                        reasonCode = "NEW_MESSAGE_TEXT_VISIBLE_AND_COMPOSER_CLEARED",
                        action = UniversalInteractionAction.SEND
                    )
                    if (verification.isVerifiedSuccess) {
                        TaskActionJournal.markVerified(context, journalId)
                    } else {
                        TaskActionJournal.markUnknown(context, journalId)
                    }
                    finish(
                        if (verification.isVerifiedSuccess) {
                            "ظهر نص الرسالة الجديدة في واجهة المحادثة بعد الإرسال. هذا لا يثبت وصولها أو قراءتها."
                        } else {
                            "قبل التطبيق طلب الإرسال، لكن دليل النتيجة غير كافٍ. راجع المحادثة يدوياً."
                        },
                        if (verification.isVerifiedSuccess) true else null
                    )
                    return
                }
                if (android.os.SystemClock.uptimeMillis() >= deadline) {
                    finished = true
                    TaskActionJournal.markUnknown(context, journalId)
                    finish(
                        "قبل التطبيق طلب الإرسال مرة واحدة، لكن لم أتمكن من تأكيد ظهور رسالة جديدة. لم أعد الإرسال؛ راجع المحادثة يدوياً.",
                        null
                    )
                    return
                }
                if (!handler.postDelayed(this, 120L)) {
                    finished = true
                    TaskActionJournal.markUnknown(context, journalId)
                    finish(
                        "تعذر جدولة متابعة التحقق من نتيجة الإرسال؛ لم أكرر المحاولة. راجع المحادثة يدوياً.",
                        null
                    )
                }
            }
        }
        if (!handler.post(poll)) {
            finished = true
            TaskActionJournal.markUnknown(context, journalId)
            finish("تعذر بدء التحقق من نتيجة الإرسال؛ لم أكرر المحاولة. راجع المحادثة يدوياً.", null)
        }
    }
}
