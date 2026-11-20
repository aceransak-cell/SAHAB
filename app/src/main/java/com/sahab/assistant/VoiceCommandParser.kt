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
        val text = normalize(raw)

        if (listOf("توقف عن الاستماع", "وقف الاستماع", "اسكت يا سحاب", "ايقاف الاستماع").any(text::contains)) {
            return SahabCommand.StopListening
        }

        // ChatGPT aliases: "افتح شات"، "افتح جي بي تي"، "افتح يا سمسم"، etc.
        val openVerb = listOf("افتح", "فتح", "شغل", "شغل لي", "روح", "اذهب", "ودني", "انتقل").any(text::contains)
        val chatAliases = listOf(
            "chatgpt", "chat gpt", "شات جي بي تي", "شات جيبتي", "شات جيب تي",
            "جي بي تي", "جيبتي", "جيبيتي", "شات", "الشات", "يا سمسم", "ياسمسم"
        )
        if (openVerb && chatAliases.any(text::contains)) {
            return SahabCommand.OpenChatGPT
        }

        val callMatch = Regex("(?:اتصل|كلم|دق)\\s+(?:على|علي|ب|بال)?\\s*(.+)").find(text)
        if (callMatch != null) {
            val contactName = callMatch.groupValues[1].trim()
            if (contactName.isNotBlank()) return SahabCommand.CallContact(contactName)
        }

        val percent = Regex("(?:اضاءة|الاضاءة|سطوع|السطوع)\\s*(?:الى|ل)?\\s*(\\d{1,3})\\s*%?")
            .find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (percent != null) return SahabCommand.Brightness(percent.coerceIn(0, 10))

        if (text.contains("ارفع") && (text.contains("اضاءة") || text.contains("سطوع"))) return SahabCommand.BrightnessUp
        if ((text.contains("خفف") || text.contains("خفض") || text.contains("قلل") || text.contains("وطي")) &&
            (text.contains("اضاءة") || text.contains("سطوع") || text.contains("النور"))) return SahabCommand.BrightnessDown

        val up = listOf("اطلع", "اصعد", "فوق", "للاعلي", "ارفع الصفحة", "اسحب فوق").any(text::contains)
        val down = listOf("انزل", "انزل الصفحة", "تحت", "للاسفل", "اسحب تحت", "مرر لاسفل").any(text::contains)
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

    private fun normalize(raw: String): String {
        return raw.lowercase()
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
            .replace("ـ", "")
            .replace("أ", "ا")
            .replace("إ", "ا")
            .replace("آ", "ا")
            .replace("ى", "ي")
            .replace(Regex("[،؛.!؟?,]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
