package com.sahab.assistant


object SahabTaskPlanner {
    private val chatAliases = listOf("chatgpt", "chat gpt", "شات جي بي تي", "شات جيبتي", "شات جيب تي", "جي بي تي", "جيبتي", "جيبيتي", "شات", "الشات", "يا سمسم", "ياسمسم")

    /**
     * Plans a complete spoken goal. Existing specialized patterns get first
     * refusal; otherwise explicit clause boundaries are decomposed atomically.
     * A compound plan is returned only when every clause is understood.
     */
    fun plan(raw: String): SahabTaskPlan? {
        val clauses = splitExplicitGoalClauses(raw)
        if (clauses.size < 2) return planAtomic(raw)

        val clausePlans = clauses.map { clause -> planAtomic(clause) ?: return@map null }
        if (clausePlans.any { it == null }) {
            // Preserve the established write-then-send grammar, whose first
            // clause is intentionally a payload rather than a standalone task.
            val establishedCompound = planAtomic(raw)
            return establishedCompound?.takeIf { plan ->
                val establishedWriteAndSend =
                    plan.actions.any { it is SahabTaskAction.TypeText } &&
                        SahabTaskAction.SendMessage in plan.actions
                val singleWebSearch = plan.actions.singleOrNull()
                    .let { it as? SahabTaskAction.OpenUrl }
                    ?.url
                    ?.startsWith("https://www.google.com/search?q=") == true
                establishedWriteAndSend || singleWebSearch
            }
        }
        val actions = clausePlans.filterNotNull().flatMap { it.actions }
        if (actions.isEmpty()) return null

        val steps = mutableListOf<SahabTaskStep>()
        var previousStepId: String? = null
        clausePlans.filterNotNull().forEachIndexed { clauseIndex, clausePlan ->
            clausePlan.actions.forEachIndexed { actionIndex, action ->
                val stepId = "goal-${clauseIndex + 1}-step-${actionIndex + 1}"
                val dependencies = if (actionIndex > 0) {
                    setOf("goal-${clauseIndex + 1}-step-$actionIndex")
                } else {
                    previousStepId?.let(::setOf) ?: emptySet()
                }
                steps += SahabTaskStep(stepId, action, dependencies)
                previousStepId = stepId
            }
        }

        val description = clausePlans.filterNotNull().joinToString(" ثم ") { it.description }
        val graph = SahabTaskGraph(steps)
        if (!graph.validate(actions).isValid) return null
        return SahabTaskPlan(description, actions, graph)
    }

    /**
     * Split only on explicit temporal/sequence language. The conjunction "و"
     * is deliberately not a separator because it commonly occurs inside names
     * and verbatim user payloads.
     */
    private fun splitExplicitGoalClauses(raw: String): List<String> {
        val separator = Regex(
            "\\s*(?:،?\\s*(?:ثم|وبعدها|وبعد ذلك|بعد ذلك)\\s*|\\s*;\\s*)",
            RegexOption.IGNORE_CASE
        )
        return raw.split(separator)
            .map { it.trim().trim(',', '،', ';', ' ') }
            .filter { it.isNotBlank() }
    }

    private fun planAtomic(raw: String): SahabTaskPlan? {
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
            SahabTaskAction.OpenUrl("https://www.google.com/search?q=" + TaskDestinationResolver.encodeQueryComponent(query), "نتائج البحث")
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
                val known = TaskDestinationResolver.knownWebsite(site)
                if (known != null) return SahabTaskPlan("فتح موقع $site", listOf(SahabTaskAction.OpenUrl(known, site)))
                val direct = TaskDestinationResolver.normalizeWebsite(site)
                if (direct != null) return SahabTaskPlan("فتح موقع $site", listOf(SahabTaskAction.OpenUrl(direct, site)))
                return SahabTaskPlan("البحث عن الموقع $site", listOf(SahabTaskAction.OpenUrl("https://www.google.com/search?q=" + TaskDestinationResolver.encodeQueryComponent(site), "نتائج الموقع")))
            }
            val directWebsite = TaskDestinationResolver.normalizeDeepLink(targetText)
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



    private fun normalize(raw: String): String = ArabicCommandVocabulary.normalize(raw)
}
