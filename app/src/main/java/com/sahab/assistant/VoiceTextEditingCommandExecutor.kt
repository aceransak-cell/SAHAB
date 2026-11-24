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
                reportVerified(
                    action = "SELECT_ALL",
                    verified = SahabAccessibilityService.selectAllInFocusedField(),
                    source = ActionEvidenceSource.FOCUSED_TEXT,
                    successMessage = "حددت النص كاملاً وتحققت من حدود التحديد.",
                    failureMessage = "لم أتمكن من التحقق من تحديد النص كاملاً."
                )
            }
            is SahabCommand.SelectTextRange -> {
                reportVerified(
                    action = "SELECT_TEXT_RANGE",
                    verified = SahabAccessibilityService.selectTextRange(command.startText, command.endText),
                    source = ActionEvidenceSource.FOCUSED_TEXT,
                    successMessage = "حددت المقطع المطلوب وتحققت من حدود التحديد.",
                    failureMessage = "لم أتمكن من التحقق من تحديد المقطع المطلوب."
                )
            }
            SahabCommand.DeletePreviousWord -> {
                reportVerified(
                    action = "DELETE_PREVIOUS_WORD",
                    verified = SahabAccessibilityService.deletePreviousWord(),
                    source = ActionEvidenceSource.FOCUSED_TEXT,
                    successMessage = "حذفت الكلمة السابقة وتحققت من النص الناتج.",
                    failureMessage = "لم أتمكن من حذف الكلمة السابقة والتحقق من النتيجة."
                )
            }
            SahabCommand.DeleteSelection -> {
                reportVerified(
                    action = "DELETE_SELECTION",
                    verified = SahabAccessibilityService.deleteSelection(),
                    source = ActionEvidenceSource.FOCUSED_TEXT,
                    successMessage = "حذفت النص المحدد وتحققت من النتيجة.",
                    failureMessage = "لم أجد تحديداً صالحاً للحذف أو تعذر التحقق من النتيجة."
                )
            }
            SahabCommand.DeleteAllText -> {
                reportVerified(
                    action = "DELETE_ALL_TEXT",
                    verified = SahabAccessibilityService.deleteAllText(),
                    source = ActionEvidenceSource.FOCUSED_TEXT,
                    successMessage = "أفرغت حقل الكتابة وتحققت من خلوه.",
                    failureMessage = "لم أتمكن من إفراغ الحقل والتحقق من النتيجة."
                )
            }
            SahabCommand.InsertNewLine -> {
                reportVerified(
                    action = "INSERT_NEW_LINE",
                    verified = SahabAccessibilityService.insertNewLine(),
                    source = ActionEvidenceSource.FOCUSED_TEXT,
                    successMessage = "أضفت سطراً جديداً وتحققت من النص الناتج.",
                    failureMessage = "الحقل لا يدعم سطراً جديداً أو تعذر التحقق من التعديل."
                )
            }
            is SahabCommand.ReplaceText -> {
                reportVerified(
                    action = "REPLACE_TEXT",
                    verified = SahabAccessibilityService.replaceText(command.oldText, command.newText),
                    source = ActionEvidenceSource.FOCUSED_TEXT,
                    successMessage = "استبدلت النص بعد العثور على تطابق واحد والتحقق من النتيجة.",
                    failureMessage = "لم أجد تطابقاً واحداً واضحاً أو تعذر التحقق؛ لم أستبدل نصاً بديلاً."
                )
            }
            SahabCommand.UndoTextEdit -> {
                reportVerified(
                    action = "UNDO_TEXT_EDIT",
                    verified = SahabAccessibilityService.undoTextEdit(),
                    source = ActionEvidenceSource.FOCUSED_TEXT,
                    successMessage = "تراجعت عن آخر تعديل وتحققت من استعادة النص السابق.",
                    failureMessage = "لا يوجد تعديل حديث صالح للتراجع أو تعذر التحقق من الاستعادة."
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
