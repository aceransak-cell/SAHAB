package com.sahab.assistant

/**
 * Scores rule-based command matches separately from the parser's recognition rules.
 * Keeping confidence policy isolated makes intent parsing easier to extend and test.
 */
internal object VoiceCommandConfidenceScorer {
    fun score(command: SahabCommand, text: String): Triple<Float, String, String?> {
        val explicitChatAliases = listOf(
            "chatgpt", "chat gpt", "شات جي بي تي", "شات جيبتي",
            "شات جيب تي", "جي بي تي", "جيبتي", "جيبيتي"
        )
        val genericChatAliases = listOf("شات", "الشات", "يا سمسم", "ياسمسم")
        val sendVerbs = listOf(
            "ارسل", "ارسلها", "ارسال", "ابعث", "ابعثها", "ابعت", "ابعتها",
            "ارسل الرسالة", "ابعث الرسالة"
        )
        val sendExact = sendVerbs + listOf("ارسل الرساله", "ابعث الرساله")

        val metadata = when (command) {
            SahabCommand.StopQuestionCapture ->
                Triple(0.95f, "stop_question_capture", null)
            SahabCommand.OpenChatGPT -> when {
                explicitChatAliases.any(text::contains) ->
                    Triple(0.95f, "open_chatgpt_explicit", null)
                genericChatAliases.any(text::contains) ->
                    Triple(0.65f, "open_chatgpt_generic", "generic chat alias is ambiguous")
                else -> Triple(0.85f, "open_chatgpt", null)
            }
            SahabCommand.SendMessage -> when {
                sendExact.any { text == it } ->
                    Triple(0.95f, "send_exact", null)
                sendVerbs.any { text.startsWith("$it ") } ->
                    Triple(0.55f, "send_with_payload", "verb with payload may need TypeText first")
                else -> Triple(0.9f, "tap_send_button", null)
            }
            is SahabCommand.Brightness ->
                Triple(0.9f, "brightness_percent", null)
            is SahabCommand.TypeText ->
                Triple(0.95f, "type_text", null)
            is SahabCommand.AcademicQuestion ->
                Triple(0.5f, "academic_fallback", "academic keyword matched after action rules")
            else -> Triple(0.85f, command::class.simpleName ?: "matched_rule", null)
        }
        return metadata
    }
}
