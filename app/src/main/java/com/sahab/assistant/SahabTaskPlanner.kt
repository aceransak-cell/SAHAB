package com.sahab.assistant


object SahabTaskPlanner {
    private val chatAliases = listOf("chatgpt", "chat gpt", "شات جي بي تي", "شات جيبتي", "شات جيب تي", "جي بي تي", "جيبتي", "جيبيتي", "شات", "الشات", "يا سمسم", "ياسمسم")

    /**
     * Decomposes explicit sequence markers and action-led conjunctions, then
     * infers only prerequisites guaranteed by the requested action semantics.
     * A compound plan is returned only when every clause is understood.
     */
    fun plan(raw: String): SahabTaskPlan? {
        val clauses = splitGoalClauses(raw)
        if (clauses.size < 2) {
            planMultiSourceSearch(raw)?.let { return it }
            if (hasMultiSourceSearchShape(raw)) return null
            return planAtomic(raw)
        }

        val clausePlans = clauses.map { clause ->
            planMultiSourceSearch(clause)
                ?: if (hasMultiSourceSearchShape(clause)) null else planAtomic(clause)
        }
        if (clausePlans.any { it == null }) {
            if (clauses.any { hasMultiSourceSearchShape(it) && planMultiSourceSearch(it) == null }) {
                return null
            }
            // Preserve established grammars whose payload is not a standalone
            // command, without allowing a broad app-launch match to swallow a goal.
            val establishedCompound = planAtomic(raw)
            return establishedCompound?.takeIf { plan ->
                val writesToChat = plan.actions.contains(SahabTaskAction.OpenChatGPT) &&
                    plan.actions.any { it is SahabTaskAction.TypeText }
                val establishedWriteAndSend =
                    plan.actions.any { it is SahabTaskAction.TypeText } &&
                        SahabTaskAction.SendMessage in plan.actions
                val singleWebSearch = plan.actions.singleOrNull()
                    .let { it as? SahabTaskAction.OpenUrl }
                    ?.url
                    ?.startsWith("https://www.google.com/search?q=") == true
                writesToChat || establishedWriteAndSend || singleWebSearch
            }
        }

        val completePlans = clausePlans.filterNotNull()
        val actions = completePlans.flatMap { it.actions }
        if (actions.isEmpty()) return null

        val hasExplicitSequence = containsExplicitSequence(raw)
        val graph = buildDependencyGraph(actions, preserveSpokenOrder = hasExplicitSequence)
        if (!graph.validate(actions).isValid) return null

        val description = completePlans.joinToString(
            if (hasExplicitSequence) " ثم " else "، "
        ) { it.description }
        return SahabTaskPlan(description, actions, graph)
    }

    fun isUnresolvedMultiSourceSearch(raw: String): Boolean =
        hasMultiSourceSearchShape(raw) && planMultiSourceSearch(raw) == null

    /**
     * Expands a search over several explicitly named, known app aliases into
     * one independently verifiable search action per source. Unknown source
     * names are never guessed or converted into browser searches.
     */
    private fun planMultiSourceSearch(raw: String): SahabTaskPlan? {
        val text = normalize(raw)
        val searchByQuery = Regex(
            "^(?:ابحث|دور|فتش)(?:\\s+لي)?\\s+(?:عن|على|علي)\\s+(.+)\\s+(?:في|داخل)\\s+(.+)$"
        ).find(text)
        val searchBySources = Regex(
            "^(?:ابحث|دور|فتش)(?:\\s+لي)?\\s+(?:في|داخل)\\s+(.+?)\\s+(?:عن|على|علي)\\s+(.+)$"
        ).find(text)

        val query: String
        val sourcesText: String
        when {
            searchByQuery != null -> {
                query = searchByQuery.groupValues[1].trim()
                sourcesText = searchByQuery.groupValues[2].trim()
            }
            searchBySources != null -> {
                sourcesText = searchBySources.groupValues[1].trim()
                query = searchBySources.groupValues[2].trim()
            }
            else -> return null
        }

        val sources = sourcesText.split(Regex("\\s+و\\s*"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (sources.size !in 2..4 || query.isBlank()) return null
        if (sources.any { source -> !isKnownAppAlias(source) }) return null

        val cleanQuery = VoiceCommandParser.removeEmoji(query).trim()
        if (cleanQuery.isBlank()) return null
        val actions = sources.map { source ->
            SahabTaskAction.SearchInApp(source, cleanQuery)
        }
        return SahabTaskPlan(
            description = "البحث عن $cleanQuery في " + sources.joinToString(" و"),
            actions = actions
        )
    }

    private fun hasMultiSourceSearchShape(raw: String): Boolean {
        val text = normalize(raw)
        val sourceText = Regex(
            "^(?:ابحث|دور|فتش)(?:\\s+لي)?\\s+(?:عن|على|علي)\\s+(.+)\\s+(?:في|داخل)\\s+(.+)$"
        ).find(text)?.groupValues?.get(2)
            ?: Regex(
                "^(?:ابحث|دور|فتش)(?:\\s+لي)?\\s+(?:في|داخل)\\s+(.+?)\\s+(?:عن|على|علي)\\s+(.+)$"
            ).find(text)?.groupValues?.get(1)
            ?: return false
        return sourceText.split(Regex("\\s+و\\s*"))
            .count { it.isNotBlank() } >= 2
    }

    private fun isKnownAppAlias(source: String): Boolean {
        val normalized = AppCatalog.normalize(source)
        return AppAliasCatalog.aliases.keys.any { AppCatalog.normalize(it) == normalized } ||
            AppAliasCatalog.aliases.values.any { AppCatalog.normalize(it) == normalized }
    }

    /**
     * Explicit temporal markers preserve the spoken order. A bare conjunction
     * splits only when it introduces another recognizable action verb, avoiding
     * accidental edits to names and verbatim text payloads.
     */
    private fun splitGoalClauses(raw: String): List<String> {
        val separator = Regex(
            "\\s*(?:،?\\s*(?:ثم|وبعدها|وبعد ذلك|بعد ذلك)\\s*|" +
                "\\s+و(?=(?:افتح|شغل|ابحث|دور|فتش|اكتب|ارسل|ابعث|انتقل|اقرأ|لخص)\\s)|\\s*;\\s*)",
            RegexOption.IGNORE_CASE
        )
        return raw.split(separator)
            .map { it.trim().trim(',', '،', ';', ' ') }
            .filter { it.isNotBlank() }
    }

    private fun containsExplicitSequence(raw: String): Boolean =
        Regex("(?:^|\\s)ثم(?:\\s|$)|وبعدها|وبعد ذلك|بعد ذلك|;")
            .containsMatchIn(raw)

    /**
     * Infer only dependencies guaranteed by the action semantics. This is not
     * permission to invent missing actions or execute independent UI operations
     * concurrently.
     */
    private fun buildDependencyGraph(
        actions: List<SahabTaskAction>,
        preserveSpokenOrder: Boolean
    ): SahabTaskGraph {
        val steps = actions.mapIndexed { index, action ->
            val id = "goal-step-${index + 1}"
            val dependencies = linkedSetOf<String>()

            if (preserveSpokenOrder && index > 0) {
                dependencies += "goal-step-$index"
            } else if (!preserveSpokenOrder) {
                when (action) {
                    is SahabTaskAction.TypeText -> {
                        if (action.chatComposerOnly) {
                            actions.indices.firstOrNull { candidate ->
                                actions[candidate] == SahabTaskAction.OpenChatGPT
                            }?.let { dependencies += "goal-step-${it + 1}" }
                        }
                    }
                    SahabTaskAction.SendMessage -> {
                        actions.indices.lastOrNull { candidate ->
                            candidate < index && actions[candidate] is SahabTaskAction.TypeText
                        }?.let { dependencies += "goal-step-${it + 1}" }
                    }
                    is SahabTaskAction.SearchInApp -> {
                        actions.indices.firstOrNull { candidate ->
                            val prerequisite = actions[candidate] as? SahabTaskAction.OpenInstalledApp
                            candidate != index && prerequisite != null &&
                                AppCatalog.normalize(prerequisite.spokenName) ==
                                AppCatalog.normalize(action.spokenName)
                        }?.let { dependencies += "goal-step-${it + 1}" }
                    }
                    else -> Unit
                }
            }

            SahabTaskStep(id, action, dependencies)
        }
        return SahabTaskGraph(steps)
    }


    private fun planAtomic(raw: String): SahabTaskPlan? {
        val text = normalize(raw)
        if (text.isBlank()) return null
        // Explicit Google web searches are handled by the grounded search engine,
        // not converted into a browser-opening URL action.
        if (GoogleSearchCommandParser.parse(raw) != null) return null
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

        val reverseAppSearch = Regex("^(?:ابحث|دور|فتش)(?:\\s+لي)?\\s+(?:عن|على|علي)\\s+(.+)\\s+(?:في|داخل)\\s+(.+)$").find(text)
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
        // Only create a send plan when the user explicitly requested sending.
        // Separate the send instruction first, then parse the text payload so field
        // targeting phrases never leak into the literal text being typed.
        val sendSuffix = Regex(
            """\s*(?:(?:ثم|و)\s*)?(?:ارسل(?:ه|ها)?|أرسل(?:ه|ها)?|ابعث(?:ه|ها)?|ابعت(?:ه|ها)?|اضغط(?:\s+على)?\s+(?:زر\s+)?(?:الارسال|الإرسال)|اضغط\s+ارسال)\s*[.!؟?،,؛;]*$"""
        )
        val sendMatch = sendSuffix.find(raw.trim())
        if (sendMatch != null) {
            val beforeSend = raw.trim().substring(0, sendMatch.range.first).trim()
            val writePrefix = Regex(
                """^(?:اكتب(?:\s+لي)?|دون|دوّن|سجل|ادخل|أدخل|ضع)\s+(.+)$"""
            ).find(beforeSend)

            if (writePrefix != null) {
                var payload = writePrefix.groupValues[1].trim()
                payload = payload.replaceFirst(
                    Regex("""^(?:في|داخل)\s+(?:حقل|الخانة)(?:\s+(?:الرسالة|النص))?\s+"""),
                    ""
                )
                payload = payload.replace(
                    Regex("""\s+(?:في|داخل)\s+(?:حقل|الخانة)(?:\s+(?:الرسالة|النص))?$"""),
                    ""
                ).trim()

                val message = VoiceCommandParser.removeEmoji(payload).trim()
                if (message.isNotBlank()) return SahabTaskPlan(
                    "كتابة النص ثم إرساله",
                    listOf(SahabTaskAction.TypeText(message), SahabTaskAction.SendMessage)
                )
            }
        }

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

        return null
    }



    private fun normalize(raw: String): String = ArabicCommandVocabulary.normalize(raw)
}
