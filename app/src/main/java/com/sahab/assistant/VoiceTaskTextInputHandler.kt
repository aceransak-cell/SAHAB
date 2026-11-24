package com.sahab.assistant

import android.os.Handler

/**
 * Owns text entry and irreversible message submission for a single task run.
 * The exact typed text and package are retained only in this in-memory handler
 * so a later SendMessage step can be constrained to that exact field value.
 */
internal class VoiceTaskTextInputHandler(
    private val handler: Handler,
    private val taskState: TaskExecutionState,
    private val isCurrentTask: (Long) -> Boolean,
    private val saveStatus: (String) -> Unit
) {
    private var lastTypedText = ""
    private var lastTypedPackage = ""
    private var fieldAttempts = 0

    fun executeTypeText(
        action: SahabTaskAction.TypeText,
        index: Int,
        generation: Long,
        retryBudget: Int,
        runStep: (Int) -> Unit,
        finish: (String, Boolean?) -> Unit
    ) {
        {
            if (!isCurrentTask(generation)) return
            val transaction = if (action.chatComposerOnly) {
                SahabAccessibilityService.typeIntoMessageFieldTransaction(action.text)
            } else {
                SahabAccessibilityService.typeTextTransaction(action.text)
            }
            if (transaction == null) {
                finish("تعذر بدء معاملة الكتابة؛ لم أرسل شيئاً.", null)
                return
            }
            if (!transaction.isVerifiedSuccess) {
                val message = when (transaction.outcome) {
                    ActionOutcome.AMBIGUOUS ->
                        "وصل طلب الكتابة لكن تعذر تأكيد الحقل نفسه والنتيجة. أوقفت المهمة دون إعادة المحاولة أو الإرسال."
                    ActionOutcome.VERIFIED_FAILURE ->
                        "لم تنجح الكتابة الآمنة (${transaction.reasonCode}). لم أكرر العملية ولم أرسل شيئاً."
                    ActionOutcome.VERIFIED_SUCCESS ->
                        "تم التحقق من الكتابة."
                }
                finish(message, false)
                return
            }
            fieldAttempts = 0
            lastTypedText = action.text
            lastTypedPackage = transaction.target?.packageName.orEmpty()
            saveStatus("تأكدت من الكتابة على الحقل نفسه. أتابع الخطوة التالية...")
            if (isCurrentTask(generation)) runStep(index + 1)
            return
        }

        val typed = if (action.chatComposerOnly) {
            SahabAccessibilityService.typeIntoMessageField(action.text)
        } else {
            SahabAccessibilityService.typeText(action.text)
        }
        if (!typed && fieldAttempts < 4) {
            fieldAttempts++
            if (!VoiceTaskRetryPolicy.allowRetry(taskState, retryBudget)) {
                finish("بلغت المهمة حد إعادة المحاولة الآمن.", null)
                return
            }
            saveStatus("أنتظر ظهور خانة الرسالة وأحاول تحديدها...")
            taskState.waiting()
            handler.postDelayed({ runStep(index) }, 700L)
        } else if (!typed) {
            finish("لم أتعرف بأمان على خانة الرسالة بعد عدة محاولات. لم أكتب أو أرسل شيئاً.", null)
        } else {
            fieldAttempts = 0
            lastTypedText = action.text
            lastTypedPackage = SahabAccessibilityService.currentPackage().orEmpty()
            saveStatus("كتبت النص. أتحقق من ظهوره في الحقل...")
            handler.postDelayed({
                if (!isCurrentTask(generation)) return@postDelayed
                val actualText = SahabAccessibilityService.readFocusedFieldText()
                val textMatches = VoiceTaskActionVerifier.typedTextMatches(
                    action.text,
                    actualText,
                    lastTypedPackage,
                    SahabAccessibilityService.currentPackage()
                )
                val verification = VoiceTaskActionVerifier.classify(
                    actionAccepted = true,
                    postconditionVerified = textMatches,
                    evidenceFresh = true,
                    evidenceSource = ActionEvidenceSource.FOCUSED_TEXT,
                    reasonCode = if (textMatches) "TYPED_TEXT_MATCHED" else "TYPED_TEXT_MISMATCH"
                )
                if (verification.isVerifiedSuccess) {
                    saveStatus("تأكدت من ظهور النص. أنتقل إلى الخطوة التالية...")
                    runStep(index + 1)
                } else {
                    finish("لم أتحقق من ظهور النص في حقل الكتابة. لن أرسل شيئاً.", false)
                }
            }, 300L)
        }
    }

    fun executeSendMessage(
        generation: Long,
        finish: (String, Boolean?) -> Unit
    ) {
        // A task may send only the exact text it typed in the same app.
        // If the user navigated elsewhere or the field changed, stop.
        val targetPackage = SahabAccessibilityService.currentPackage().orEmpty()
        val focusedText = SahabAccessibilityService.readFocusedFieldText()
            .orEmpty().trim()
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

        // Sending is irreversible. Never retry automatically.
        val sendKey = "SEND|$targetPackage|$focusedText"
        if (!RecentActionGuard.allow(sendKey)) {
            finish("تجاهلت محاولة إرسال مكررة خلال ثوانٍ قليلة لحماية المحادثة.", null)
            return
        }
        val textToVerify = focusedText
        val beforeSignature = SahabAccessibilityService.currentScreenSignature()
        val sendAccepted = SahabAccessibilityService.sendMessage()
        if (!sendAccepted) {
            finish("لم أتحقق من تنفيذ الإرسال؛ أبقيت المهمة متوقفة لتجنب إرسال مكرر.", null)
        } else {
            saveStatus("أرسلت طلب الإرسال مرة واحدة. أتحقق من ظهور الرسالة...")
            handler.postDelayed({
                if (!isCurrentTask(generation)) return@postDelayed
                val afterSignature = SahabAccessibilityService.currentScreenSignature()
                val textAppeared = textToVerify.isNotBlank() &&
                    SahabAccessibilityService.screenContainsText(textToVerify)
                val messageVisible = VoiceTaskActionVerifier.messageSendVerified(
                    beforeSignature,
                    afterSignature,
                    textToVerify,
                    textAppeared
                )
                val verification = VoiceTaskActionVerifier.classify(
                    actionAccepted = true,
                    postconditionVerified = if (messageVisible) true else null,
                    evidenceFresh = afterSignature != null,
                    evidenceSource = if (messageVisible) {
                        ActionEvidenceSource.VISIBLE_SCREEN_TEXT
                    } else {
                        ActionEvidenceSource.SCREEN_SIGNATURE
                    },
                    reasonCode = if (messageVisible) "MESSAGE_VISIBLE_AFTER_SEND" else "SEND_OUTCOME_UNCONFIRMED"
                )
                finish(
                    if (verification.isVerifiedSuccess) "تم إرسال السؤال وظهر نصه في المحادثة."
                    else "أُرسل طلب الإرسال مرة واحدة، لكن لم أتحقق من ظهور الرسالة. راجع المحادثة يدوياً.",
                    if (verification.isVerifiedSuccess) true else null
                )
            }, 900L)
        }
    }
}
