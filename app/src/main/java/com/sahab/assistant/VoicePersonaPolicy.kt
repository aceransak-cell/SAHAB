package com.sahab.assistant

data class VoiceStyle(val pitch: Float, val speechRate: Float)

object VoicePersonaPolicy {
    fun styleFor(contextText: String): VoiceStyle {
        val text = contextText.lowercase()
        val requestedFunny = listOf("بأسلوب مضحك", "بطريقة مضحكة", "امزح", "نكتة").any(text::contains)
        val urgent = listOf("تحذير", "خطر", "منخفضة جداً", "انخفاض البطارية", "تعذر", "فشل").any(text::contains)
        val technical = listOf(
            "معادلة", "قانون", "فيزياء", "كيمياء", "رياضيات", "التصبن",
            "سرعة الضوء", "التصوبن", "نيوتن", "الكتلة", "التسارع", "المعادلة"
        ).any(text::contains)

        return when {
            requestedFunny -> VoiceStyle(pitch = 1.18f, speechRate = 1.08f)
            urgent -> VoiceStyle(pitch = 0.88f, speechRate = 0.92f)
            technical -> VoiceStyle(pitch = 0.96f, speechRate = 0.98f)
            else -> VoiceStyle(pitch = 1.0f, speechRate = 1.0f)
        }
    }
}
