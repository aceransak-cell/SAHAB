package com.sahab.assistant

/**
 * Parses explicit editing and clipboard commands.
 * Kept separate from navigation, media and accessibility intent rules.
 */
internal object VoiceTextEditingCommandParser {
    fun parse(text: String, raw: String): SahabCommand? {
        // Recognize explicit formatting intent, but execute only when a target-specific
        // formatting capability and verifiable postcondition are available.
        val formatStyle = when {
            listOf("اجعل النص عريض", "خلي النص عريض", "خط عريض", "bold").any { text == it || text.contains(it) } ->
                SahabCommand.TextFormatStyle.BOLD
            listOf("اجعل النص مائل", "خلي النص مائل", "خط مائل", "italic").any { text == it || text.contains(it) } ->
                SahabCommand.TextFormatStyle.ITALIC
            listOf("ضع خط تحت النص", "سطر تحت النص", "تسطير النص", "underline").any { text == it || text.contains(it) } ->
                SahabCommand.TextFormatStyle.UNDERLINE
            listOf("اشطب النص", "يتوسطه خط", "خط على النص", "strikethrough", "strike through").any { text == it || text.contains(it) } ->
                SahabCommand.TextFormatStyle.STRIKETHROUGH
            else -> null
        }
        if (formatStyle != null) return SahabCommand.FormatText(formatStyle)
        if (listOf("اخف لوحة المفاتيح", "اخفي لوحة المفاتيح", "اغلق لوحة المفاتيح", "سكر الكيبورد", "اخف الكيبورد", "dismiss keyboard").any { text == it || text.contains(it) }) return SahabCommand.DismissKeyboard
        if (listOf("حدد الكل", "حدد النص كله", "اختار الكل", "select all").any { text == it || text.contains(it) }) return SahabCommand.SelectAllText
        if (listOf("احذف الكلمة السابقة", "امسح الكلمة السابقة", "امسح اخر كلمة", "احذف اخر كلمة", "احذف آخر كلمة").any { text == it || text.contains(it) }) return SahabCommand.DeletePreviousWord
        if (listOf("احذف المحدد", "امسح المحدد", "احذف النص المحدد", "امسح النص المحدد").any { text == it || text.contains(it) }) return SahabCommand.DeleteSelection
        if (listOf("امسح النص كله", "احذف النص كله", "امسح كل النص", "افرغ الحقل", "افرغ النص").any { text == it || text.contains(it) }) return SahabCommand.DeleteAllText
        if (listOf("سطر جديد", "انزل سطر", "ابدأ سطر جديد", "ابدا سطر جديد", "انتقل لسطر جديد").any { text == it || text.contains(it) }) return SahabCommand.InsertNewLine
        if (listOf("تراجع عن اخر تعديل", "تراجع عن آخر تعديل", "تراجع عن الكتابة", "undo").any { text == it || text == "تراجع" }) return SahabCommand.UndoTextEdit
        val replaceMatch = Regex("^(?:استبدل|بدل)(?:\\s+كلمة)?\\s+(.+?)\\s+(?:بـ|ب|بدلا\\s+من)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw.trim())
        if (replaceMatch != null) {
            val oldText = VoiceCommandParser.removeEmoji(replaceMatch.groupValues[1].trim())
            val newText = VoiceCommandParser.removeEmoji(replaceMatch.groupValues[2].trim())
            if (oldText.isNotBlank() && newText.isNotBlank()) return SahabCommand.ReplaceText(oldText, newText)
        }
        val selectionRange = Regex("^(?:حدد|ظلل|ظلّل)\\s+من\\s+(.+?)\\s+(?:الى|الي)\\s+(.+)$").find(text)
        if (selectionRange != null) return SahabCommand.SelectTextRange(
            selectionRange.groupValues[1].trim(), selectionRange.groupValues[2].trim()
        )
        if (listOf("انسخ امر ترمكس", "انسخ كود ترمكس", "انسخ امر تيرمكس", "انسخ كود تيرمكس", "انسخ الكود من شات جي بي تي", "انسخ كود الشات", "copy termux command", "copy termux code").any { text == it || text.startsWith(it + " ") }) return SahabCommand.CopyChatGptCodeBlock
        if (listOf("انسخ المحدد", "انسخ", "copy").any { text == it || text.startsWith(it + " ") }) return SahabCommand.CopySelection
        if (listOf("الصق النص", "الصق", "لصق", "paste").any { text == it || text.startsWith(it + " ") }) return SahabCommand.PasteIntoField
        return null
    }
}
