package com.sahab.assistant

import android.net.Uri

sealed class SahabTaskAction {
    data object OpenChatGPT : SahabTaskAction()
    data class TypeText(val text: String, val chatComposerOnly: Boolean = false) : SahabTaskAction()
    data object SendMessage : SahabTaskAction()
    data class OpenInstalledApp(val spokenName: String) : SahabTaskAction()
    data class ClickScreenElement(val target: String) : SahabTaskAction()
    data class SearchInApp(val spokenName: String, val query: String) : SahabTaskAction()
    data class SearchCurrentApp(val query: String) : SahabTaskAction()
    data class OpenUrl(val url: String, val label: String) : SahabTaskAction()
}

data class SahabTaskPlan(val description: String, val actions: List<SahabTaskAction>)

object SahabBrain {
    private val chatAliases = listOf("chatgpt", "chat gpt", "شات جي بي تي", "شات جيبتي", "شات جيب تي", "جي بي تي", "جيبتي", "جيبيتي", "شات", "الشات", "يا سمسم", "ياسمسم")

    fun plan(raw: String): SahabTaskPlan? {
        val text = normalize(raw)
        if (text.isBlank()) return null
        if (listOf("الشاشة الرئيسية", "الصفحة الرئيسية", "افتح الرئيسية", "افتح التطبيقات", "التطبيقات المفتوحة",
                "التطبيقات الأخيرة", "التطبيقات الاخيرة", "التطبيقات الحديثة").any(text::contains)) return null
        if (Regex("^(?:افتح|اختار|اختر|اضغط|انقر)(?:\\s+(?:على|علي))?\\s+(?:(?:ال)?(?:نتيجة|عنصر|خيار)\\s+)?(?:ال)?(?:اول|اولى|اولي|ثاني|ثانية|ثانيه|ثالث|ثالثة|ثالثه|رابع|رابعة|رابعه)(?:\\s+(?:نتيجة|عنصر|خيار))?$").matches(text)) return null
        if (Regex("^(?:افتح|اختار|اختر|اضغط|انقر)(?:\\s+(?:على|علي))?\\s+(?:هذا|هذه|ذلك|تلك|هذي|هاذا|هذيك|هذا العنصر|العنصر السابق)$").matches(text)) return null
        val aliases = chatAliases.sortedByDescending { it.length }.joinToString("|") { Regex.escape(normalize(it)) }
        val ask = Regex("^(?:افتح\\s+)?(?:$aliases)\\s*(?:و\\s*)?(?:اساله|اسال|قل\\s+له|قول\\s+له|اكتب\\s+له)\\s*(?:عن\\s*)?(.+)$").find(text)
            ?: Regex("^اسال\\s+(?:$aliases)\\s*(?:عن\\s*)?(.+)$").find(text)
        val rawChatQuestion = Regex(
            "^(?:افتح\\s+)?(?:chatgpt|chat gpt|شات جي بي تي|شات جيبتي|شات جيب تي|جي بي تي|جيبتي|جيبيتي|شات|الشات|يا سمسم|ياسمسم)(?:و\\s*|\\s+و\\s*)?\\s*(?:اسأله|اساله|اسأل|اسال|قل\\s+له|قول\\s+له|اكتب\\s+له)\\s*(?:عن\\s*)?(.+)$",
            RegexOption.IGNORE_CASE
        ).find(raw.trim())?.groupValues?.get(1)
            ?: Regex(
                "^اسأل\\s+(?:chatgpt|chat gpt|شات جي بي تي|شات جيبتي|شات جيب تي|جي بي تي|جيبتي|جيبيتي|شات|الشات|يا سمسم|ياسمسم)\\s*(?:عن\\s*)?(.+)$",
                RegexOption.IGNORE_CASE
            ).find(raw.trim())?.groupValues?.get(1)
        val question = (rawChatQuestion ?: ask?.groupValues?.get(1))
            ?.trim()?.trimStart(':', '،', ' ')
            ?.let { VoiceCommandParser.removeEmoji(it) }
        if (!question.isNullOrBlank()) return SahabTaskPlan("فتح تطبيق ChatGPT وطرح السؤال", listOf(
            SahabTaskAction.OpenChatGPT, SahabTaskAction.TypeText(question, true), SahabTaskAction.SendMessage
        ))

        val currentAppQuery = Regex("^(?:ابحث|دور|فتش)(?:\\s+لي)?\\s+(?:في التطبيق الحالي|داخل التطبيق الحالي|في الشاشة الحالية|في التطبيق|هنا)\\s+(?:عن|على|علي)?\\s*(.+)$").find(text)
        val currentQuery = currentAppQuery?.groupValues?.get(1)?.trim()
        if (!currentQuery.isNullOrBlank()) return SahabTaskPlan("البحث داخل التطبيق الحالي عن: $currentQuery", listOf(
            SahabTaskAction.SearchCurrentApp(currentQuery)
        ))

        val appSection = Regex("^(?:افتح|روح|انتقل|ودني|دخلني)\\s+(.+?)\\s+(?:في|داخل)\\s+(.+)$").find(text)
        if (appSection != null) {
            val destination = appSection.groupValues[1].trim()
            val appName = appSection.groupValues[2].trim()
            val destinationLooksLikeApp = destination.startsWith("تطبيق ") || destination.startsWith("برنامج ")
            if (destination.isNotBlank() && appName.isNotBlank() && !destinationLooksLikeApp &&
                !listOf("التطبيق الحالي", "التطبيق المفتوح").contains(appName)) {
                return SahabTaskPlan("فتح $appName ثم الانتقال إلى $destination", listOf(
                    SahabTaskAction.OpenInstalledApp(appName),
                    SahabTaskAction.ClickScreenElement(destination)
                ))
            }
        }

        val appSearch = Regex("^(?:افتح|شغل|ودني (?:الى|الي))\\s+(.+?)\\s+(?:و)?(?:ابحث|دور|فتش)(?:\\s+لي)?\\s+(?:عن|على|علي)?\\s+(.+)$").find(text)
        if (appSearch != null) {
            val appName = appSearch.groupValues[1].trim()
            val query = appSearch.groupValues[2].trim()
            if (appName.isNotBlank() && query.isNotBlank()) return SahabTaskPlan("البحث داخل $appName عن: $query", listOf(
                SahabTaskAction.SearchInApp(appName, query)
            ))
        }

        val reverseAppSearch = Regex("^(?:ابحث|دور|فتش)(?:\\s+لي)?\\s+(?:عن|على|علي)\\s+(.+?)\\s+(?:في|داخل)\\s+(.+)$").find(text)
        if (reverseAppSearch != null) {
            val query = reverseAppSearch.groupValues[1].trim()
            val appName = reverseAppSearch.groupValues[2].trim()
            if (appName.isNotBlank() && query.isNotBlank()) return SahabTaskPlan("البحث داخل $appName عن: $query", listOf(
                SahabTaskAction.SearchInApp(appName, query)
            ))
        }

        val youtubeQuery = Regex("^(?:(?:افتح|شغل|ودني)\\s+)?(?:يوتيوب|يوتوب|youtube)(?:\\s+و)?\\s*(?:ابحث(?:\\s+لي)?(?:\\s+عن)?|دور(?:\\s+لي)?(?:\\s+(?:على|علي))?|شغل|افتح)\\s+(.+)$").find(text)
            ?: Regex("^(?:ابحث|دور|شغل|افتح)\\s+(?:عن|على|علي)?\\s*(.+?)\\s+(?:في|على|علي)\\s+(?:يوتيوب|يوتوب|youtube)$").find(text)
            ?: Regex("^(?:ابحث|دور)(?:\\s+لي)?\\s+(?:في|على|علي)\\s+(?:يوتيوب|يوتوب|youtube)\\s+(?:عن|على|علي)\\s+(.+)$").find(text)
        val yt = youtubeQuery?.groupValues?.lastOrNull()?.trim()
        if (!yt.isNullOrBlank()) return SahabTaskPlan("البحث داخل تطبيق YouTube عن: $yt", listOf(
            SahabTaskAction.SearchInApp("يوتيوب", yt)
        ))

        val googleQuery = Regex("^(?:ابحث|دور)\\s+(?:في\\s+)?(?:قوقل|جوجل|google)\\s+(?:عن|على|علي)\\s+(.+)$").find(text)
            ?: Regex("^ابحث\\s+(?:عن|على|علي)\\s+(.+)$").find(text)
        val query = googleQuery?.groupValues?.get(1)?.trim()
        if (!query.isNullOrBlank()) return SahabTaskPlan("البحث على الويب عن: $query", listOf(
            SahabTaskAction.OpenUrl("https://www.google.com/search?q=" + Uri.encode(query), "نتائج البحث")
        ))

        val explicitWebsite = text.startsWith("افتح موقع ") || text.startsWith("افتح الموقع ")
        val open = Regex("^(?:افتح|فتح|شغل|ودني|وديني|خذني|دخلني|ادخل|روح|روحلي|اذهب|انتقل|open|launch|start|go to)(?:\\s+(?:الى|الي|على|علي|لي))?\\s+(.+)$").find(text)
        val targetText = open?.groupValues?.get(1)?.trim()
        if (!targetText.isNullOrBlank()) {
            // System navigation phrases (home, back, previous app) share the same verbs
            // as app launching; leave them to VoiceCommandParser instead of treating
            // the destination as an installed-app name.
            val systemNavigation = VoiceCommandParser.parse(raw)
            if (systemNavigation is SahabCommand.Navigate ||
                systemNavigation == SahabCommand.ReturnToPreviousApp) return null
            if (explicitWebsite) {
                val site = targetText.removePrefix("موقع ").removePrefix("الموقع ").trim()
                val known = knownWebsite(site)
                if (known != null) return SahabTaskPlan("فتح موقع $site", listOf(SahabTaskAction.OpenUrl(known, site)))
                val direct = normalizeWebsite(site)
                if (direct != null) return SahabTaskPlan("فتح موقع $site", listOf(SahabTaskAction.OpenUrl(direct, site)))
                return SahabTaskPlan("البحث عن الموقع $site", listOf(SahabTaskAction.OpenUrl("https://www.google.com/search?q=" + Uri.encode(site), "نتائج الموقع")))
            }
            val directWebsite = normalizeDeepLink(targetText)
            if (directWebsite != null) return SahabTaskPlan("فتح الرابط $targetText", listOf(SahabTaskAction.OpenUrl(directWebsite, targetText)))
            val appName = targetText.removePrefix("تطبيق ").removePrefix("التطبيق ").removePrefix("برنامج ").removePrefix("the ").removeSuffix(" app").trim()
            return SahabTaskPlan("البحث عن التطبيق المثبت: $appName", listOf(SahabTaskAction.OpenInstalledApp(appName)))
        }

        val typeAndSend = Regex("^(?:اكتب(?:\\s+لي)?|دون|سجل)\\s+(.+?)\\s+(?:(?:ثم|و)\\s*)?(?:ارسل(?:ه|ها)?|ابعث(?:ه|ها)?|ابعت(?:ه|ها)?)$").find(text)
        val rawMessage = Regex(
            "^(?:اكتب(?:\\s+لي)?|دون|سجل)\\s+(.+?)\\s+(?:(?:ثم|و)\\s*)?(?:ارسل(?:ه|ها)?|ابعث(?:ه|ها)?|ابعت(?:ه|ها)?)$",
            RegexOption.IGNORE_CASE
        ).find(raw.trim())?.groupValues?.get(1)
        val message = (rawMessage ?: typeAndSend?.groupValues?.get(1))
            ?.trim()?.let { VoiceCommandParser.removeEmoji(it) }
        if (!message.isNullOrBlank()) return SahabTaskPlan("كتابة النص ثم إرساله", listOf(
            SahabTaskAction.TypeText(message), SahabTaskAction.SendMessage
        ))
        return null
    }

    private fun normalizeDeepLink(value: String): String? {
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

    private fun knownWebsite(value: String): String? {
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

    private fun normalizeWebsite(value: String): String? {
        val candidate = value.trim().removePrefix("https://").removePrefix("http://").removePrefix("www.")
        if (candidate.contains(' ') || !candidate.contains('.')) return null
        if (!Regex("^[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}(/.*)?$").matches(candidate)) return null
        return "https://$candidate"
    }

    private fun normalize(raw: String): String = ArabicCommandVocabulary.normalize(raw)
}
