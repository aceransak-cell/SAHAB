package com.sahab.assistant

/**
 * Local intent planner for short, multi-step Arabic requests.
 * It deliberately plans only actions whose meaning is explicit.
 */
sealed class SahabTaskAction {
    data object OpenChatGPT : SahabTaskAction()
    data class TypeText(val text: String, val chatComposerOnly: Boolean = false) : SahabTaskAction()
    data object SendMessage : SahabTaskAction()
}

data class SahabTaskPlan(
    val description: String,
    val actions: List<SahabTaskAction>
)

object SahabBrain {
    private val chatAliases = listOf(
        "chatgpt", "chat gpt", "شات جي بي تي", "شات جيبتي", "شات جيب تي",
        "جي بي تي", "جيبتي", "جيبيتي", "شات", "الشات", "يا سمسم", "ياسمسم"
    )

    /**
     * Returns a plan only for clear multi-step intents.
     * Simple commands continue through VoiceCommandParser unchanged.
     */
    fun plan(raw: String): SahabTaskPlan? {
        val text = normalize(raw)
        if (text.isBlank()) return null

        val aliasPattern = chatAliases
            .sortedByDescending { it.length }
            .joinToString("|") { Regex.escape(normalize(it)) }

        val askAfterOpen = Regex(
            "^(?:افتح\\s+)?(?:$aliasPattern)\\s*(?:و\\s*)?(?:اساله|اسال|قل\\s+له|قول\\s+له)\\s*(?:عن\\s+)?(.+)$"
        ).find(text)
        val askBeforeOpen = Regex(
            "^اسال\\s+(?:$aliasPattern)\\s*(?:عن\\s+)?(.+)$"
        ).find(text)

        val question = (askAfterOpen ?: askBeforeOpen)?.groupValues?.get(1)
            ?.trim()?.trimStart(':', '،', ' ')
        if (!question.isNullOrBlank()) {
            return SahabTaskPlan(
                description = "فتح ChatGPT وطرح السؤال",
                actions = listOf(
                    SahabTaskAction.OpenChatGPT,
                    SahabTaskAction.TypeText(question, chatComposerOnly = true),
                    SahabTaskAction.SendMessage
                )
            )
        }

        val typeAndSend = Regex(
            "^(?:اكتب(?:\\s+لي)?|دون|سجل)\\s+(.+?)\\s+(?:(?:ثم|و)\\s*)?(?:ارسل(?:ه|ها)?|ابعث(?:ه|ها)?|ابعت(?:ه|ها)?)$"
        ).find(text)
        val message = typeAndSend?.groupValues?.get(1)?.trim()
        if (!message.isNullOrBlank()) {
            return SahabTaskPlan(
                description = "كتابة النص ثم إرساله",
                actions = listOf(
                    SahabTaskAction.TypeText(message),
                    SahabTaskAction.SendMessage
                )
            )
        }
        return null
    }

    private fun normalize(raw: String): String = raw.lowercase()
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace("ـ", "")
        .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
        .replace("ى", "ي")
        .replace(Regex("[،؛.!؟?,:]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}
