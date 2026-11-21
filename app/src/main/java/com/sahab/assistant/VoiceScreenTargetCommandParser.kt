package com.sahab.assistant

/**
 * Parses commands that target visible elements on the current screen.
 *
 * Kept separate from general intent parsing so target-selection patterns
 * and their precedence can evolve without changing unrelated voice intents.
 */
internal object VoiceScreenTargetCommandParser {
    fun parse(text: String): SahabCommand? {
        val dragMatch = Regex("^(?:اسحب|انقل|حرك)\\s+من\\s+(.+?)\\s+(?:الى|الي)\\s+(.+)$").find(text)
        if (dragMatch != null) {
            return SahabCommand.Drag(dragMatch.groupValues[1].trim(), dragMatch.groupValues[2].trim())
        }

        val longPressMatch = Regex("^(?:اضغط مطولا|اضغط مطول|اضغط باستمرار|اكبس مطول)(?:\\s+(?:على|علي))?\\s+(.+)$").find(text)
        if (longPressMatch != null && longPressMatch.groupValues[1].isNotBlank()) {
            return SahabCommand.LongPress(longPressMatch.groupValues[1].trim())
        }

        if (Regex("^(?:اضغط|اكبس|انقر|افتح|اختار|اختر)(?:\\s+(?:على|علي))?\\s+(?:هذا|هذه|ذلك|تلك|هذي|هاذا|هذيك|هذا العنصر|العنصر السابق)$").matches(text)) {
            return SahabCommand.TapReference
        }

        val ordinalTap = Regex("^(?:اضغط|اكبس|انقر|اختار|اختر|افتح)(?:\\s+(?:على|علي))?\\s+(?:(?:ال)?(?:نتيجة|نتيجه|عنصر|خيار)\\s+)?(?:ال)?(اول|اولى|اولي|ثاني|ثانيه|ثانية|ثالث|ثالثه|ثالثة|رابع|رابعه|رابعة)(?:\\s+(?:نتيجة|عنصر|خيار))?$").find(text)
        if (ordinalTap != null) {
            val index = when (ordinalTap.groupValues[1]) {
                "اول", "اولى", "اولي" -> 0
                "ثاني", "ثانيه", "ثانية" -> 1
                "ثالث", "ثالثه", "ثالثة" -> 2
                else -> 3
            }
            return SahabCommand.TapOrdinal(index)
        }

        val tapMatch = Regex("^(?:اضغط|اكبس|انقر)(?:\\s+(?:على|علي))?\\s+(.+)$").find(text)
        if (tapMatch != null && tapMatch.groupValues[1].isNotBlank()) {
            return SahabCommand.Tap(tapMatch.groupValues[1].trim())
        }
        return null
    }
}
