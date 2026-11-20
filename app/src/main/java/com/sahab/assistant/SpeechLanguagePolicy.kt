package com.sahab.assistant

import android.speech.tts.TextToSpeech
import java.util.Locale

object SpeechLanguagePolicy {
    data class LanguageOption(val tag: String, val label: String, val installed: Boolean)

    fun availableLanguages(engine: TextToSpeech?): List<LanguageOption> {
        val installed = try { engine?.availableLanguages.orEmpty() } catch (_: Exception) { emptySet() }
        val wanted = listOf(Locale("ar") to "العربية", Locale.US to "English", Locale("ru") to "Русский", Locale("sv") to "Svenska")
        return wanted.map { (locale, label) -> LanguageOption(locale.toLanguageTag(), label, installed.any { it.language == locale.language }) }
    }

    fun localeFor(text: String, engine: TextToSpeech?): Locale {
        val target = when {
            text.any { it.code in 0x0400..0x04FF } -> Locale("ru")
            text.any { it in 'A'..'Z' || it in 'a'..'z' } && !text.any { it.code in 0x0600..0x06FF } -> Locale.US
            else -> Locale("ar")
        }
        val available = try { engine?.availableLanguages.orEmpty() } catch (_: Exception) { emptySet() }
        return if (available.any { it.language == target.language }) target
        else if (available.any { it.language == "ar" }) Locale("ar")
        else engine?.defaultVoice?.locale ?: Locale.getDefault()
    }
}
