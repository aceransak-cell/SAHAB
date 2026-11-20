package com.sahab.assistant

sealed class SahabCommand {
    data class Scroll(val direction: Direction, val steps: Int) : SahabCommand()
    data class Brightness(val percent: Int) : SahabCommand()
    data object BrightnessUp : SahabCommand()
    data object BrightnessDown : SahabCommand()
    data object OpenChatGPT : SahabCommand()
    data class CallContact(val name: String) : SahabCommand()
    data object StopListening : SahabCommand()
    data object Unknown : SahabCommand()

    enum class Direction { UP, DOWN }
}

object VoiceCommandParser {
    fun parse(raw: String): SahabCommand {
        val text = raw.lowercase()
            .replace("أ", "ا")
            .replace("إ", "ا")
            .replace("آ", "ا")
            .replace("ى", "ي")
            .trim()

        if (listOf("توقف عن الاستماع", "وقف الاستماع", "اسكت يا سحاب", "ايقاف الاستماع").any(text::contains)) {
            return SahabCommand.StopListening
        }

        val callMatch = Regex("(?:اتصل|كلم|دق)\\s+(?:على|علي|ب|بال)?\\s*(.+)").find(text)
        if (callMatch != null) {
            val contactName = callMatch.groupValues[1].trim()
            if (contactName.isNotBlank()) return SahabCommand.CallContact(contactName)
        }

        if (text.contains("chatgpt") || text.contains("شات جي بي تي") || text.contains("شات جيبتي")) {
            if (text.contains("افتح") || text.contains("شغل") || text.contains("روح") || text.contains("اذهب")) {
                return SahabCommand.OpenChatGPT
            }
        }

        val percent = Regex("(?:اضاءة|الاضاءة|سطوع|السطوع)\\s*(?:الى|ل)?\\s*(\\d{1,3})\\s*%?")
            .find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (percent != null) return SahabCommand.Brightness((percent.coerceIn(0, 10)))

        if (text.contains("ارفع") && (text.contains("اضاءة") || text.contains("سطوع"))) return SahabCommand.BrightnessUp
        if ((text.contains("خفف") || text.contains("خفض") || text.contains("قلل") || text.contains("وطي")) &&
            (text.contains("اضاءة") || text.contains("سطوع") || text.contains("النور"))) return SahabCommand.BrightnessDown

        val up = listOf("اطلع", "اصعد", "فوق", "للأعلى", "للاعلي", "ارفع الصفحة", "اسحب فوق").any(text::contains)
        val down = listOf("انزل", "انزل الصفحة", "تحت", "للأسفل", "اسحب تحت", "مرر لاسفل").any(text::contains)
        if (up || down) {
            val steps = when {
                text.contains("كثير") || text.contains("بعيد") || text.contains("عدة مرات") -> 5
                text.contains("شوي") || text.contains("قليلا") || text.contains("قليل") -> 1
                else -> 2
            }
            return SahabCommand.Scroll(if (up) SahabCommand.Direction.UP else SahabCommand.Direction.DOWN, steps)
        }

        return SahabCommand.Unknown
    }
}
