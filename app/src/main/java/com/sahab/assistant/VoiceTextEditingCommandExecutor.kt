package com.sahab.assistant

import android.content.Context

/**
 * Executes text-field and clipboard operations independently from navigation,
 * media and task lifecycle command dispatch.
 */
internal class VoiceTextEditingCommandExecutor(
    private val context: Context,
    private val isDictationMode: () -> Boolean,
    private val saveStatus: (String) -> Unit
) {
    fun execute(command: SahabCommand): Boolean {
        when (command) {
            SahabCommand.DismissKeyboard -> {
                val ok = SahabAccessibilityService.dismissKeyboard()
                SahabDiagnostics.record(context, "KEYBOARD_DISMISS", ok)
                saveStatus(if (ok) "أغلقت لوحة المفاتيح." else "لا يوجد حقل نشط يمكن إغلاق لوحة مفاتيحه.")
            }
            SahabCommand.CopySelection -> {
                val ok = SahabAccessibilityService.copyFocusedText()
                SahabDiagnostics.record(context, "COPY_TEXT", ok)
                saveStatus(if (ok) "نسخت النص المحدد أو النص المقروء من الشاشة إلى الحافظة وتحققت منه." else "لم أجد نصاً مقروءاً أو تحديداً صالحاً للنسخ في الشاشة الحالية.")
            }
            SahabCommand.CopyChatGptCodeBlock -> {
                val ok = SahabAccessibilityService.copyChatGptCodeBlock()
                SahabDiagnostics.record(context, "COPY_CHATGPT_CODE_BLOCK", ok)
                saveStatus(
                    if (ok) "نسخت محتوى مربع الكود من زر النسخ الخاص به في ChatGPT فقط. لم أنسخ نص الرسالة."
                    else "لم أنسخ شيئاً: افتح ChatGPT واترك مربع كود واحداً ظاهراً بزر «Copy code / نسخ الكود» واضح. لن أستخدم نسخ الرسالة أو OCR بديلاً."
                )
            }
            SahabCommand.PasteIntoField -> {
                val ok = SahabAccessibilityService.pasteIntoFocusedField()
                SahabDiagnostics.record(context, "PASTE_TEXT", ok)
                saveStatus(if (ok) "لصقت محتوى الحافظة في الحقل النشط." else "افتح حقل كتابة نشطاً وحاول اللصق.")
            }
            SahabCommand.SelectAllText -> {
                val ok = SahabAccessibilityService.selectAllInFocusedField()
                SahabDiagnostics.record(context, "SELECT_ALL", ok)
                saveStatus(if (ok) "حددت النص داخل الحقل النشط." else "لم أجد نصاً في حقل كتابة نشط.")
            }
            is SahabCommand.SelectTextRange -> {
                val ok = SahabAccessibilityService.selectTextRange(command.startText, command.endText)
                SahabDiagnostics.record(context, "SELECT_TEXT_RANGE", ok)
                saveStatus(if (ok) "حددت المقطع المطلوب." else "لم أجد الكلمتين المحددتين داخل حقل الكتابة النشط.")
            }
            SahabCommand.DeletePreviousWord -> {
                val ok = SahabAccessibilityService.deletePreviousWord()
                SahabDiagnostics.record(context, "DELETE_PREVIOUS_WORD", ok)
                saveStatus(if (ok) "حذفت الكلمة السابقة من الحقل النشط." else "لم أتمكن من تحديد الكلمة السابقة في الحقل النشط.")
            }
            SahabCommand.DeleteSelection -> {
                val ok = SahabAccessibilityService.deleteSelection()
                SahabDiagnostics.record(context, "DELETE_SELECTION", ok)
                saveStatus(if (ok) "حذفت النص المحدد." else "لا يوجد تحديد نصي صالح للحذف.")
            }
            SahabCommand.DeleteAllText -> {
                val ok = SahabAccessibilityService.deleteAllText()
                SahabDiagnostics.record(context, "DELETE_ALL_TEXT", ok)
                saveStatus(if (ok) "أفرغت حقل الكتابة." else "لم أجد نصاً في حقل كتابة نشط.")
            }
            SahabCommand.InsertNewLine -> {
                val ok = SahabAccessibilityService.insertNewLine()
                SahabDiagnostics.record(context, "INSERT_NEW_LINE", ok)
                saveStatus(if (ok) "أضفت سطراً جديداً." else "الحقل الحالي لا يدعم إدراج سطر جديد أو لا يوجد حقل نشط.")
            }
            is SahabCommand.ReplaceText -> {
                val ok = SahabAccessibilityService.replaceText(command.oldText, command.newText)
                SahabDiagnostics.record(context, "REPLACE_TEXT", ok)
                saveStatus(if (ok) "استبدلت النص المطلوب بعد العثور على تطابق واحد." else "لم أجد تطابقاً واحداً واضحاً للنص المطلوب استبداله؛ لم أغيّر الحقل.")
            }
            SahabCommand.UndoTextEdit -> {
                val ok = SahabAccessibilityService.undoTextEdit()
                SahabDiagnostics.record(context, "UNDO_TEXT_EDIT", ok)
                saveStatus(if (ok) "تراجعت عن آخر تعديل نفذه سحاب." else "لا يوجد تعديل حديث يمكن التراجع عنه بأمان.")
            }
            is SahabCommand.TypeText -> {
                val ok = if (isDictationMode()) {
                    SahabAccessibilityService.appendText(command.text)
                } else {
                    SahabAccessibilityService.typeText(command.text)
                }
                saveStatus(if (ok) "أدخلت النص في الحقل النشط" else "افتح حقل الكتابة واضغط عليه أولاً")
            }
            else -> return false
        }
        return true
    }
}
