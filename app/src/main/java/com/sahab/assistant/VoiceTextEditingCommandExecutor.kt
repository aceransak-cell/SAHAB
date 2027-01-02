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
                reportTransaction(
                    "COPY_TEXT",
                    SahabAccessibilityService.copyFocusedTextTransaction(),
                    "نسخت النص المحدد أو محتوى الحقل النشط وتحققت من الحافظة.",
                    "لم أجد نصاً صالحاً للنسخ أو تغير الحقل قبل تنفيذ العملية.",
                    "بدأ تحديث الحافظة لكن تعذر التحقق من محتواها."
                )
            }
            SahabCommand.CopyChatGptCodeBlock -> {
                reportTransaction(
                    "COPY_CHATGPT_CODE_BLOCK",
                    SahabAccessibilityService.copyChatGptCodeBlockTransaction(),
                    "تغيرت الحافظة بعد الضغط على زر نسخ الكود.",
                    "لم أجد زر نسخ كود وحيداً صالحاً، أو تغيرت نافذته قبل الضغط.",
                    "قُبل الضغط لكن تعذر إثبات تحديث الحافظة؛ راجعها ولن أكرر النسخ تلقائياً."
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
            is SahabCommand.FormatText -> {
                val styleName = when (command.style) {
                    SahabCommand.TextFormatStyle.BOLD -> "عريض"
                    SahabCommand.TextFormatStyle.ITALIC -> "مائل"
                    SahabCommand.TextFormatStyle.UNDERLINE -> "تحته خط"
                    SahabCommand.TextFormatStyle.STRIKETHROUGH -> "يتوسطه خط"
                }
                SahabDiagnostics.record(context, "FORMAT_TEXT_${command.style.name}", false)
                saveStatus(
                    "فهمت طلب تنسيق النص ($styleName)، لكن لم أغير النص. " +
                        "التنسيق غير متاح بعد لهذا التطبيق لأنني لا أملك دليلاً موثوقاً " +
                        "على تطبيق النمط والتحقق منه."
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
                val result = if (dictation) {
                    SahabAccessibilityService.appendTextTransaction(command.text)
                } else {
                    SahabAccessibilityService.typeTextTransaction(
                        command.text,
                        SahabAccessibilityService.currentPackage().orEmpty()
                    )
                }
                reportTransaction(
                    if (dictation) "DICTATION_APPEND" else "TYPE_TEXT",
                    result,
                    if (dictation) {
                        "أضفت النص إلى الحقل وتحققت من النص وموضع المؤشر."
                    } else {
                        "أدخلت النص في الحقل وتحققت من مطابقته."
                    },
                    "لم أتمكن من إدخال النص قبل قبول العملية.",
                    "قد يكون النص أُدخل، لكن تعذر التحقق من النص أو المؤشر."
                )
            }
            else -> return false
        }
        return true
    }
}
