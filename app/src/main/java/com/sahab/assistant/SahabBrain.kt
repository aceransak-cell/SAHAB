package com.sahab.assistant

import android.net.Uri

sealed class SahabTaskAction {
    data object OpenChatGPT : SahabTaskAction()
    data class TypeText(val text: String, val chatComposerOnly: Boolean = false) : SahabTaskAction()
    data object SendMessage : SahabTaskAction()
    data class OpenAppOrWeb(val packageName: String, val fallbackUrl: String, val label: String) : SahabTaskAction()
    data class OpenUrl(val url: String, val label: String) : SahabTaskAction()
}

data class SahabTaskPlan(val description: String, val actions: List<SahabTaskAction>)

object SahabBrain {
    private val chatAliases = listOf("chatgpt", "chat gpt", "شات جي بي تي", "شات جيبتي", "شات جيب تي", "جي بي تي", "جيبتي", "جيبيتي", "شات", "الشات", "يا سمسم", "ياسمسم")
    private data class AppTarget(val aliases: List<String>, val packageName: String, val url: String)
    private val appTargets = listOf(
        AppTarget(listOf("يوتيوب", "youtube", "يوتوب"), "com.google.android.youtube", "https://www.youtube.com"),
        AppTarget(listOf("كروم", "chrome", "قوقل كروم"), "com.android.chrome", "https://www.google.com"),
        AppTarget(listOf("واتساب", "واتس اب", "whatsapp"), "com.whatsapp", "https://web.whatsapp.com"),
        AppTarget(listOf("تيليجرام", "تلغرام", "telegram"), "org.telegram.messenger", "https://web.telegram.org"),
        AppTarget(listOf("انستغرام", "انستجرام", "instagram"), "com.instagram.android", "https://www.instagram.com"),
        AppTarget(listOf("تيك توك", "tiktok"), "com.zhiliaoapp.musically", "https://www.tiktok.com"),
        AppTarget(listOf("سبوتيفاي", "spotify"), "com.spotify.music", "https://open.spotify.com"),
        AppTarget(listOf("خرائط قوقل", "خرائط جوجل", "google maps"), "com.google.android.apps.maps", "https://maps.google.com"),
        AppTarget(listOf("جيميل", "gmail", "جي ميل"), "com.google.android.gm", "https://mail.google.com"),
        AppTarget(listOf("فيسبوك", "facebook"), "com.facebook.katana", "https://www.facebook.com"),
        AppTarget(listOf("اكس", "تويتر", "twitter", "x"), "com.twitter.android", "https://x.com"),
        AppTarget(listOf("نتفلكس", "نتفليكس", "netflix"), "com.netflix.mediaclient", "https://www.netflix.com"),
        AppTarget(listOf("شاهد", "shahid"), "com.mbc.shahid", "https://shahid.mbc.net"),
        AppTarget(listOf("ويكيبيديا", "wikipedia"), "org.wikipedia", "https://www.wikipedia.org"),
        AppTarget(listOf("قوقل", "جوجل", "google"), "com.google.android.googlequicksearchbox", "https://www.google.com")
    )

    fun plan(raw: String): SahabTaskPlan? {
        val text = normalize(raw)
        if (text.isBlank()) return null
        val aliases = chatAliases.sortedByDescending { it.length }.joinToString("|") { Regex.escape(normalize(it)) }
        val ask = Regex("^(?:افتح\\s+)?(?:$aliases)\\s*(?:و\\s*)?(?:اساله|اسال|قل\\s+له|قول\\s+له)\\s*(?:عن\\s*)?(.+)$").find(text)
            ?: Regex("^اسال\\s+(?:$aliases)\\s*(?:عن\\s*)?(.+)$").find(text)
        val question = ask?.groupValues?.get(1)?.trim()?.trimStart(':', '،', ' ')
        if (!question.isNullOrBlank()) return SahabTaskPlan("فتح ChatGPT وطرح السؤال", listOf(
            SahabTaskAction.OpenChatGPT, SahabTaskAction.TypeText(question, true), SahabTaskAction.SendMessage
        ))

        val youtubeQuery = Regex("^(?:(?:افتح|شغل|ودني)\\s+)?(?:يوتيوب|يوتوب|youtube)(?:\\s+و)?\\s*(?:ابحث(?:\\s+لي)?(?:\\s+عن)?|دور(?:\\s+لي)?(?:\\s+على)?|شغل|افتح)\\s+(.+)$").find(text)
            ?: Regex("^(?:ابحث|دور|شغل|افتح)\\s+(?:عن|على)?\\s*(.+?)\\s+(?:في|على)\\s+(?:يوتيوب|يوتوب|youtube)$").find(text)
        val yt = youtubeQuery?.groupValues?.lastOrNull()?.trim()
        if (!yt.isNullOrBlank()) return SahabTaskPlan("البحث في YouTube عن: $yt", listOf(
            SahabTaskAction.OpenUrl("https://www.youtube.com/results?search_query=" + Uri.encode(yt), "نتائج YouTube")
        ))

        val googleQuery = Regex("^(?:ابحث|دور)\\s+(?:في\\s+)?(?:قوقل|جوجل|google)\\s+(?:عن|على)\\s+(.+)$").find(text)
            ?: Regex("^ابحث\\s+(?:عن|على)\\s+(.+)$").find(text)
        val query = googleQuery?.groupValues?.get(1)?.trim()
        if (!query.isNullOrBlank()) return SahabTaskPlan("البحث على الويب عن: $query", listOf(
            SahabTaskAction.OpenUrl("https://www.google.com/search?q=" + Uri.encode(query), "نتائج البحث")
        ))

        val open = Regex("^(?:افتح|شغل|ودني|روح\\s+الى|انتقل\\s+الى)\\s+(.+)$").find(text)
        val targetText = open?.groupValues?.get(1)?.trim()?.removePrefix("موقع ")?.trim()
        if (!targetText.isNullOrBlank()) {
            val app = appTargets.firstOrNull { target -> target.aliases.any { normalize(it) == targetText || targetText.contains(normalize(it)) } }
            if (app != null) return SahabTaskPlan("فتح $targetText", listOf(
                SahabTaskAction.OpenAppOrWeb(app.packageName, app.url, targetText)
            ))
            val directUrl = normalizeWebsite(targetText)
            if (directUrl != null) return SahabTaskPlan("فتح الموقع $targetText", listOf(SahabTaskAction.OpenUrl(directUrl, targetText)))
            return SahabTaskPlan("البحث عن الموقع $targetText", listOf(
                SahabTaskAction.OpenUrl("https://www.google.com/search?q=" + Uri.encode(targetText), "نتائج الموقع")
            ))
        }

        val typeAndSend = Regex("^(?:اكتب(?:\\s+لي)?|دون|سجل)\\s+(.+?)\\s+(?:(?:ثم|و)\\s*)?(?:ارسل(?:ه|ها)?|ابعث(?:ه|ها)?|ابعت(?:ه|ها)?)$").find(text)
        val message = typeAndSend?.groupValues?.get(1)?.trim()
        if (!message.isNullOrBlank()) return SahabTaskPlan("كتابة النص ثم إرساله", listOf(
            SahabTaskAction.TypeText(message), SahabTaskAction.SendMessage
        ))
        return null
    }

    private fun normalizeWebsite(value: String): String? {
        val candidate = value.trim().removePrefix("https://").removePrefix("http://").removePrefix("www.")
        if (candidate.contains(' ') || !candidate.contains('.')) return null
        if (!Regex("^[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}(/.*)?$").matches(candidate)) return null
        return "https://$candidate"
    }

    private fun normalize(raw: String): String = raw.lowercase()
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "").replace("ـ", "")
        .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ى", "ي")
        .replace(Regex("[،؛.!؟?,:]"), " ").replace(Regex("\\s+"), " ").trim()
}
