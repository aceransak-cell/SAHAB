package com.sahab.assistant

import android.content.Context

/**
 * Dispatches text editing and clipboard commands.
 * Success is reported only when the underlying controller verifies its postcondition.
 */
internal class VoiceTextEditingCommandExecutor(
    private val context: Context,
    private val isDictationMode: () -> Boolean,
    private val saveStatus: (String) -> Unit
) {
    private fun reportVerified(
        action: String,
        verified: Boolean,
        source: ActionEvidenceSource,
        successMessage: String,
        failureMessage: String
    ) {
        val result = VoiceTaskActionVerifier.classify(
            // The legacy Boolean APIs combine precondition, dispatch and
            // postcondition checks. A false value cannot prove which failed.
            // Keep it ambiguous instead of claiming a definite rejection.
            actionAccepted = true,
            postconditionVerified = if (verified) true else null,
            evidenceFresh = verified,
            evidenceSource = source,
            reasonCode = if (verified) "${action}_POSTCONDITION_VERIFIED" else "${action}_POSTCONDITION_UNCONFIRMED"
        )
        SahabDiagnostics.record(context, action, result.isVerifiedSuccess)
        saveStatus(if (result.isVerifiedSuccess) successMessage else "لم أتمكن من تأكيد النتيجة: $failureMessage")
    }

    private fun reportTransaction(
        action: String,
        result: UniversalInteractionResult?,
        successMessage: String,
        failureMessage: String,
        ambiguousMessage: String
    ) {
        if (result == null) {
            SahabDiagnostics.record(context, action, false)
            saveStatus("خدمة إمكانية الوصول غير متاحة؛ لم أنفذ العملية.")
            return
        }
        SahabDiagnostics.record(context, action, result.isVerifiedSuccess)
        saveStatus(
            when (result.outcome) {
                ActionOutcome.VERIFIED_SUCCESS -> successMessage
                ActionOutcome.VERIFIED_FAILURE -> failureMessage
                ActionOutcome.AMBIGUOUS ->
                    "$ambiguousMessage لن أكرر العملية تلقائياً؛ راجع الحقل قبل أي محاولة أخرى."
                ActionOutcome.NOT_APPLICABLE -> "تعذر تحديد نتيجة العملية."
            }
        )
    }

    private fun reportKeyboardDismiss(accepted: Boolean) {
        val result = VoiceTaskActionVerifier.classify(
            actionAccepted = accepted,
            postconditionVerified = null,
            evidenceFresh = false,
            evidenceSource = ActionEvidenceSource.NONE,
            reasonCode = if (accepted) "KEYBOARD_DISMISS_UNCONFIRMED" else "KEYBOARD_DISMISS_REJECTED"
        )
        SahabDiagnostics.record(context, "KEYBOARD_DISMISS", result.isVerifiedSuccess)
        saveStatus(
            when (result.outcome) {
                ActionOutcome.VERIFIED_FAILURE -> "لم أتمكن من إرسال طلب إغلاق لوحة المفاتيح."
                ActionOutcome.AMBIGUOUS -> "أرسلت طلب إغلاق لوحة المفاتيح، لكن Android لم يقدم دليلاً يؤكد اختفاءها."
                ActionOutcome.VERIFIED_SUCCESS -> "أغلقت لوحة المفاتيح."
                ActionOutcome.NOT_APPLICABLE -> "تعذر تحديد نتيجة إغلاق لوحة المفاتيح."
            }
        )
    }

    fun execute(command: SahabCommand): Boolean {
        when (command) {
            SahabCommand.DismissKeyboard -> {
                reportKeyboardDismiss(SahabAccessibilityService.dismissKeyboard())
            }
            SahabCommand.CopySelection -> {
                reportVerified(
                    action = "COPY_TEXT",
                    verified = SahabAccessibilityService.copyFocusedText(),
                    source = ActionEvidenceSource.CLIPBOARD,
                    successMessage = "نسخت النص إلى الحافظة وتحققت من محتواها.",
                    failureMessage = "لم أجد نصاً صالحاً للنسخ أو تعذر التحقق من محتوى الحافظة."
                )
            }
            SahabCommand.CopyChatGptCodeBlock -> {
                reportVerified(
                    action = "COPY_CHATGPT_CODE_BLOCK",
                    verified = SahabAccessibilityService.copyChatGptCodeBlock(),
                    source = ActionEvidenceSource.CLIPBOARD,
                    successMessage = "نسخت محتوى مربع الكود من زر النسخ الخاص به وتحققت من الحافظة.",
                    failureMessage = "لم أنسخ شيئاً: يلزم مربع كود واحد ظاهر بزر «Copy code / نسخ الكود» واضح."
                )
            }
            SahabCommand.PasteIntoField -> {
                val result = SahabAccessibilityService.pasteIntoFocusedFieldTransaction()
                if (result == null) {
                    SahabDiagnostics.record(context, "PASTE_TEXT", false)
                    saveStatus("خدمة إمكانية الوصول غير متاحة؛ لم أنفذ اللصق.")
                } else {
                    SahabDiagnostics.record(context, "PASTE_TEXT", result.isVerifiedSuccess)
                    saveStatus(
                        when (result.outcome) {
                            ActionOutcome.VERIFIED_SUCCESS ->
                                "لصقت محتوى الحافظة وتحققت من النص على الحقل نفسه."
                            ActionOutcome.VERIFIED_FAILURE ->
                                "لم يكتمل اللصق أو رُفض قبل ثبوت التغيير؛ لم أكرر العملية."
                            ActionOutcome.AMBIGUOUS ->
                                "قد يكون اللصق نُفذ، لكن تعذر التحقق من الحقل نفسه. راجع النص؛ لن أكرر اللصق تلقائياً."
                            ActionOutcome.NOT_APPLICABLE ->
                                "تعذر تحديد نتيجة عملية اللصق."
                        }
                    )
                }
            }
            SahabCommand.SelectAllText -> {
                reportTransaction(
                    "SELECT_ALL",
                    SahabAccessibilityService.selectAllInFocusedFieldTransaction(),
                    "حددت النص كاملاً وتحققت من حدود التحديد.",
                    "لم أتمكن من تحديد النص كاملاً قبل قبول العملية.",
                    "قُبل طلب التحديد لكن تعذر التحقق من حدوده."
                )
            }
            is SahabCommand.SelectTextRange -> {
                reportTransaction(
                    "SELECT_TEXT_RANGE",
                    SahabAccessibilityService.selectTextRangeTransaction(command.startText, command.endText),
                    "حددت المقطع المطلوب وتحققت من حدود التحديد.",
                    "لم أتمكن من تحديد المقطع قبل قبول العملية.",
                    "قُبل طلب التحديد لكن تعذر التحقق من حدوده."
                )
            }
            SahabCommand.DeletePreviousWord -> {
                reportTransaction(
                    "DELETE_PREVIOUS_WORD",
                    SahabAccessibilityService.deletePreviousWordTransaction(),
                    "حذفت الكلمة السابقة وتحققت من النص وموضع المؤشر.",
                    "لم أتمكن من حذف الكلمة السابقة قبل قبول العملية.",
                    "قُبل الحذف لكن تعذر التحقق من النص أو المؤشر."
                )
            }
            SahabCommand.DeleteSelection -> {
                reportTransaction(
                    "DELETE_SELECTION",
                    SahabAccessibilityService.deleteSelectionTransaction(),
                    "حذفت النص المحدد وتحققت من النص وموضع المؤشر.",
                    "لم أجد تحديداً صالحاً للحذف قبل قبول العملية.",
                    "قُبل الحذف لكن تعذر التحقق من النص أو المؤشر."
                )
            }
            SahabCommand.DeleteAllText -> {
                reportTransaction(
                    "DELETE_ALL_TEXT",
                    SahabAccessibilityService.deleteAllTextTransaction(),
                    "أفرغت حقل الكتابة وتحققت من خلوه وموضع المؤشر.",
                    "لم أتمكن من إفراغ الحقل قبل قبول العملية.",
                    "قُبل التفريغ لكن تعذر التحقق من الحقل أو المؤشر."
                )
            }
            SahabCommand.InsertNewLine -> {
                reportTransaction(
                    "INSERT_NEW_LINE",
                    SahabAccessibilityService.insertNewLineTransaction(),
                    "أضفت سطراً جديداً وتحققت من النص وموضع المؤشر.",
                    "الحقل لا يدعم سطراً جديداً أو لم تُقبل العملية.",
                    "قُبل إدراج السطر لكن تعذر التحقق من النص أو المؤشر."
                )
            }
            is SahabCommand.ReplaceText -> {
                reportTransaction(
                    "REPLACE_TEXT",
                    SahabAccessibilityService.replaceTextTransaction(command.oldText, command.newText),
                    "استبدلت النص بعد العثور على تطابق واحد وتحققت من النص وموضع المؤشر.",
                    "لم أجد تطابقاً واحداً واضحاً قبل قبول العملية.",
                    "قُبل الاستبدال لكن تعذر التحقق من النص أو المؤشر."
                )
            }
            SahabCommand.UndoTextEdit -> {
                reportTransaction(
                    "UNDO_TEXT_EDIT",
                    SahabAccessibilityService.undoTextEditTransaction(),
                    "تراجعت عن آخر تعديل وتحققت من النص وموضع المؤشر.",
                    "لا يوجد تعديل حديث صالح للتراجع قبل قبول العملية.",
                    "قُبل التراجع لكن تعذر التحقق من استعادة النص أو المؤشر."
                )
            }
            is SahabCommand.TypeText -> {
                val dictation = isDictationMode()
                val verified = if (dictation) {
                    SahabAccessibilityService.appendText(command.text)
                } else {
                    SahabAccessibilityService.typeFocusedFieldVerified(command.text).first
                }
                reportVerified(
                    action = if (dictation) "DICTATION_APPEND" else "TYPE_TEXT",
                    verified = verified,
                    source = ActionEvidenceSource.FOCUSED_TEXT,
                    successMessage = if (dictation) {
                        "أضفت النص إلى الحقل وتحققت من النتيجة."
                    } else {
                        "أدخلت النص في الحقل وتحققت من مطابقته."
                    },
                    failureMessage = "لم أتمكن من إثبات إدخال النص كاملاً؛ لم أكرر الكتابة."
                )
            }
            else -> return false
        }
        return true
    }
}
