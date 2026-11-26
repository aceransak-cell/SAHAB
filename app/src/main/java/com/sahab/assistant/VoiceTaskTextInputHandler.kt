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
                finish("تغير التطبيق عن هدف المهمة أو لا يوجد تطبيق واضح في المقدمة؛ أوقفت الكتابة دون تعديل أي حقل.", false)
                return@post
            }
            if (action.chatComposerOnly && expectedPackage != "com.openai.chatgpt") {
                finish("حقل ChatGPT لا يمكن استخدامه لأن التطبيق المطلوب ليس في المقدمة.", false)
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
                finish(message, false)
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
        val textToVerify = focusedText
        val beforeSignature = SahabAccessibilityService.currentScreenSignature()
        val identicalMessageAlreadyVisible = SahabAccessibilityService.screenContainsText(focusedText)
        val sendAccepted = SahabAccessibilityService.sendMessage(targetPackage, focusedText)
        if (!sendAccepted) {
            finish("لم أتحقق من تنفيذ الإرسال؛ أبقيت المهمة متوقفة لتجنب إرسال مكرر.", null)
        } else {
            saveStatus("أرسلت طلب الإرسال مرة واحدة. أتحقق من ظهور الرسالة...")
            handler.postDelayed({
                if (!isCurrentTask(generation)) return@postDelayed
                val afterSignature = SahabAccessibilityService.currentScreenSignature()
                val samePackage = SahabAccessibilityService.currentPackage() == targetPackage
                val textAppeared = samePackage && textToVerify.isNotBlank() &&
                    SahabAccessibilityService.screenContainsText(textToVerify)
                val composerAfterSend = if (samePackage) {
                    SahabAccessibilityService.readFocusedFieldText()
                } else {
                    null
                }
                // A missing focused editor is not proof that the composer cleared.
                val composerCleared = composerAfterSend != null && composerAfterSend.isBlank()
                val messageVisible = VoiceTaskActionVerifier.messageSendVerified(
                    beforeSignature,
                    afterSignature,
                    textToVerify,
                    textAppeared,
                    composerCleared,
                    textAlreadyVisibleBefore = identicalMessageAlreadyVisible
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
                    reasonCode = if (messageVisible) "MESSAGE_VISIBLE_AFTER_SEND" else "SEND_OUTCOME_UNCONFIRMED",
                    action = UniversalInteractionAction.SEND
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
