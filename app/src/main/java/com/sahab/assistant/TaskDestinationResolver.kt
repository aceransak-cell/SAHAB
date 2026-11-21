package com.sahab.assistant

import android.net.Uri
import java.net.URLEncoder

/**
 * Resolves explicit web destinations and safely normalizes URLs/deep links.
 * App task planning remains focused on interpreting user intent.
 */
internal object TaskDestinationResolver {
    fun normalizeDeepLink(value: String): String? {
        val candidate = value.trim()
            .removePrefix("الرابط ")
            .removePrefix("رابط ")
            .removePrefix("اللينك ")
            .trim()
        if (candidate.isBlank()) return null
        if (!candidate.contains("://")) return normalizeWebsite(candidate)

        val uri = try { Uri.parse(candidate) } catch (_: Exception) { return null }
        val scheme = uri.scheme?.lowercase().orEmpty()
        return when (scheme) {
            "http", "https" -> candidate.takeIf { !uri.host.isNullOrBlank() }
            else -> candidate.takeIf { AppNavigationCatalog.packagesFor(uri).isNotEmpty() }
        }
    }

    fun knownWebsite(value: String): String? {
        val key = normalize(value)
        return when (key) {
            "يوتيوب", "youtube" -> "https://www.youtube.com"
            "واتساب", "whatsapp" -> "https://web.whatsapp.com"
            "فيسبوك", "facebook" -> "https://www.facebook.com"
            "انستغرام", "instagram" -> "https://www.instagram.com"
            "تيليجرام", "telegram" -> "https://web.telegram.org"
            "شات", "chatgpt" -> "https://chatgpt.com"
            else -> null
        }
    }

    fun normalizeWebsite(value: String): String? {
        val candidate = value.trim().removePrefix("https://").removePrefix("http://").removePrefix("www.")
        if (candidate.contains(' ') || !candidate.contains('.')) return null
        if (!Regex("^[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}(/.*)?$").matches(candidate)) return null
        return "https://$candidate"
    }

    fun encodeQueryComponent(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    fun normalize(raw: String): String = ArabicCommandVocabulary.normalize(raw)
}
