package com.sahab.assistant

object VoiceCommandParser {
    fun parse(raw: String): SahabCommand = parseWithResult(raw).command

    fun parseWithResult(raw: String): ParseResult {
        val text = normalize(raw)
        if (text.isBlank()) {
            return ParseResult(
                SahabCommand.Unknown, 0f, ParseResult.Source.UNKNOWN,
                reason = "empty input"
            )
        }

        val command = parseCommand(raw)
        if (command is SahabCommand.Unknown) {
            val emojiOnlyType = Regex(
                "^(?:اكتب(?:\\s+لي)?|املي|امل|دون|سجل نص)\\s+(.+)$"
            ).find(raw.trim())
            if (emojiOnlyType != null &&
                removeEmoji(emojiOnlyType.groupValues[1].trim()).isBlank()
            ) {
                return ParseResult(
                    SahabCommand.Unknown, 0.9f, ParseResult.Source.RULE,
                    matchedRule = "type_text_emoji_only",
                    consumedSpan = emojiOnlyType.groupValues[1].trim(),
                    reason = "emoji-only text cannot be injected reliably"
                )
            }
            return ParseResult(
                SahabCommand.Unknown, 0f, ParseResult.Source.UNKNOWN,
                reason = "no rule matched"
            )
        }

        val metadata = VoiceCommandConfidenceScorer.score(command, text)

        return ParseResult(
            command = command,
            confidence = metadata.first,
            source = ParseResult.Source.RULE,
            matchedRule = metadata.second,
            consumedSpan = raw.trim().takeIf { it.isNotEmpty() },
            reason = metadata.third
        )
    }

    /**
     * Single merge point for a future LLM intent resolver.
     * High-confidence explicit rules remain authoritative.
     */
    fun mergeWithLlm(
        ruleResult: ParseResult,
        llmResult: ParseResult?
    ): ParseResult {
        if (llmResult == null) return ruleResult
        if (ruleResult.confidence >= 0.9f) return ruleResult
        if (ruleResult.command == llmResult.command) {
            return ruleResult.copy(
                confidence = (maxOf(ruleResult.confidence, llmResult.confidence) + 0.05f)
                    .coerceAtMost(1f),
                source = ParseResult.Source.HYBRID
            )
        }
        return if (llmResult.confidence > ruleResult.confidence) llmResult else ruleResult
    }

    private fun parseCommand(raw: String): SahabCommand {
        // A direct stop phrase has priority over dictation, task planning and all other intents.
        if (StopListeningCommandMatcher.matches(raw)) return SahabCommand.StopListening

        val text = normalize(raw)
        if (text.isBlank()) return SahabCommand.Unknown

        if (listOf("انهاء وضع الاسئلة", "انهاء وضع التصوير", "اوقف وضع الاسئلة", "اغلق وضع الكاميرا", "انهاء وضع الغش").any(text::contains)) return SahabCommand.StopQuestionCapture
        if (listOf("انسخ نص الصورة", "حلل الصورة", "اختر صورة", "اختار صورة", "استورد صورة").any { text == it || text.startsWith(it + " ") }) return SahabCommand.ImportQuestionImage
        if (listOf("وضعية الغش", "وضع الغش", "افتح الكاميرا", "شغل الكاميرا", "انسخ الاسئلة", "انسخ الاسئله", "صور الاسئلة", "صور الاسئله", "السؤال التالي", "الصفحة التالية").any(text::contains)) return SahabCommand.StartQuestionCapture

        if (listOf("توقف عن الاستماع", "وقف الاستماع", "اسكت يا سحاب", "ايقاف الاستماع", "وقف سحاب", "stop listening").any(text::contains)) return SahabCommand.StopListening
        if (listOf("الغ المهمة", "الغ الطلب", "وقف المهمة", "اوقف المهمة", "تراجع عن المهمة", "الغ الامر").any(text::contains)) return SahabCommand.CancelTask

        if (ArticleReadingCommandParser.isReadAndSummarizeRequest(raw)) {
            return SahabCommand.ReadAndSummarizeCurrentArticle
        }
        GoogleSearchCommandParser.parse(raw)?.let { return it }

        if (listOf("كم البطارية", "كم نسبة البطارية", "نسبة البطارية", "البطارية كم", "كم شحن البطارية", "حالة البطارية", "كم باقي بطارية").any(text::contains)) {
            return SahabCommand.SystemStatus(SahabCommand.SystemStatus.Kind.BATTERY)
        }
        if (listOf("كم الساعة", "كم الوقت", "الوقت الحالي", "الساعة الان", "وش الوقت").any(text::contains)) {
            return SahabCommand.SystemStatus(SahabCommand.SystemStatus.Kind.TIME)
        }
        if (listOf("اعرض ذاكرة التعلم", "اعرض ملخص التعلم", "ملخص المهارات", "ماذا تعلم سحاب").any(text::contains)) return SahabCommand.ShowLearningSummary
        if (listOf("امسح ذاكرة التعلم", "احذف ذاكرة التعلم", "صفّر ذاكرة التعلم", "صفر ذاكرة التعلم").any(text::contains)) return SahabCommand.ClearLearningMemory
        if (listOf("اعرض سجل التشخيص", "اعرض التشخيص", "اعرض سجل الاخطاء", "سجل الاخطاء").any(text::contains)) return SahabCommand.ShowDiagnostics
        if (listOf("امسح سجل التشخيص", "احذف سجل التشخيص").any(text::contains)) return SahabCommand.ClearDiagnostics
        VoiceTextEditingCommandParser.parse(text, raw)?.let { return it }

        if (listOf("الشاشة الرئيسية", "الصفحة الرئيسية", "الرئيسية", "افتح الرئيسية", "روح للرئيسية", "اذهب للرئيسية", "افتح الصفحة الرئيسية", "ارجع للرئيسية", "home").any { text == it || text.endsWith(" $it") }) return SahabCommand.Navigate(SahabCommand.Navigation.HOME)
        if (listOf("ارجع", "رجوع", "للخلف", "الى الخلف", "الي الخلف", "زر الرجوع", "ارجع للصفحة السابقة", "ارجع خطوة", "عد للخلف", "رجع", "ردني", "ارجع ورا", "ارجع للوراء", "back").any { text == it || text.endsWith(" $it") }) return SahabCommand.Navigate(SahabCommand.Navigation.BACK)
        if (listOf("التطبيقات المفتوحة", "التطبيقات الأخيرة", "التطبيقات الاخيرة", "افتح التطبيقات", "التطبيقات الحديثة", "recent apps").any { text == it || text.contains(it) }) return SahabCommand.Navigate(SahabCommand.Navigation.RECENTS)
        // Normalized text turns alef maqsura into ya, so "إلى" arrives as "الي".
        if (Regex("^(?:(?:ارجع|عد|رجعني|رجع|افتح|انتقل|روح|اذهب|ودني|خذني)(?:\\s+(?:الي|الى|لل|ل))?\\s*)?(?:ال)?تطبيق\\s+(?:السابق|الاخير|الماضي)$").matches(text)) return SahabCommand.ReturnToPreviousApp
        if (listOf(
            "ارجع للتطبيق السابق", "عد الى التطبيق السابق", "عد للتطبيق السابق",
            "رجعني للتطبيق السابق", "افتح التطبيق السابق", "ارجع للتطبيق اللي كنت فيه",
            "رجعني للتطبيق اللي كنت فيه",
            "ارجع للتطبيق الاخير", "التطبيق الذي كنت فيه"
        ).any { text == it || text.contains(it) }) return SahabCommand.ReturnToPreviousApp
        if (listOf("انهي الاملاء", "انهاء الاملاء", "وقف الاملاء", "اوقف الاملاء", "خلاص املاء", "خلاص كتابة", "انهاء الكتابة الصوتية", "وقف الكتابة الصوتية").any(text::contains)) return SahabCommand.StopDictation
        if (text in setOf("اكتب", "اكتب لي", "خلني اكتب", "خليني اكتب", "ابدأ الكتابة", "ابدا الكتابة", "شغل الكتابة", "وضع الكتابة") || listOf("ابدأ الاملاء", "ابدا الاملاء", "شغل الاملاء", "فعل الاملاء", "خليني املي", "خلني املي", "ابدأ الكتابة الصوتية", "ابدا الكتابة الصوتية", "ادخل وضع الاملاء", "وضع الاملاء").any(text::contains)) return SahabCommand.StartDictation

        // Search for a requested song in an installed music app. Keep this
        // ahead of generic app-launch rules so "شغل أغنية ..." is not treated
        // as an app name.
        val musicVerb = listOf(
            "شغل", "شغلي", "اعزف", "اسمعني", "ابحث عن", "ابحث لي عن",
            "دور على", "دورلي على"
        ).firstOrNull { text.startsWith("$it ") }
        // Provider names alone mean "open that app", not "search for a
        // track". A track/music term is required to enter the search flow.
        val mentionsMusic = listOf(
            "اغنية", "اغاني", "موسيقى", "ميوزك", "song", "songs", "music",
            "سبوتيفاي", "spotify", "يوتيوب ميوزك", "youtube music", "يوتيوب", "youtube"
        ).any(text::contains)
        if (musicVerb != null && mentionsMusic) {
            val provider = when {
                listOf("سبوتيفاي", "spotify").any(text::contains) ->
                    SahabCommand.MusicProvider.SPOTIFY
                // YouTube Music contains the generic YouTube token; match it first.
                listOf("يوتيوب ميوزك", "youtube music").any(text::contains) ->
                    SahabCommand.MusicProvider.YOUTUBE_MUSIC
                listOf("يوتيوب", "youtube").any(text::contains) ->
                    SahabCommand.MusicProvider.YOUTUBE
                else -> SahabCommand.MusicProvider.AUTO
            }
            val query = text.removePrefix("$musicVerb ")
                .replace(Regex("^(?:لي\\s+)?(?:اغنية|اغاني|موسيقى|ميوزك|song|songs|music)\\s*"), "")
                .replace(Regex("\\s+(?:(?:على|علي|في)\\s+)?(?:سبوتيفاي|spotify|يوتيوب ميوزك|youtube music|يوتيوب|youtube)$"), "")
                .replace(Regex("^(?:سبوتيفاي|spotify|يوتيوب ميوزك|youtube music|يوتيوب|youtube)$"), "")
                .trim()
            if (query.isNotBlank()) return SahabCommand.PlayMusic(query, provider)
        }

        if (listOf("الاغنية التالية", "الاغنيه التاليه", "المقطع التالي", "التسجيل التالي", "التالي", "next track", "next song").any { text == it || text.endsWith(" " + it) }) {
            return SahabCommand.MediaControl(SahabCommand.MediaAction.NEXT_TRACK)
        }
        if (listOf("الاغنية السابقة", "الاغنيه السابقه", "المقطع السابق", "التسجيل السابق", "السابق", "previous track", "previous song").any { text == it || text.endsWith(" " + it) }) {
            return SahabCommand.MediaControl(SahabCommand.MediaAction.PREVIOUS_TRACK)
        }
        if (text.contains("الصوت") || text.contains("صوت")) {
            val volume = VoiceCommandNumberParser.extract(text)
            if (volume != null && listOf("ارفع", "اخفض", "خفض", "قلل", "خفف", "اجعل", "اضبط", "خلي", "خل").any(text::contains)) {
                return SahabCommand.Volume(volume.coerceIn(0, 100))
            }
            if (listOf("ارفع", "زيد", "علي", "زود").any(text::contains)) return SahabCommand.VolumeAdjust(1)
            if (listOf("اخفض", "خفض", "قلل", "خفف", "وطي", "نزل").any(text::contains)) return SahabCommand.VolumeAdjust(-1)
        }
        if (listOf("اكتم الصوت", "كتم الصوت", "اسكت الفيديو", "mute").any(text::contains)) return SahabCommand.MediaControl(SahabCommand.MediaAction.MUTE)
        if (listOf("الغاء كتم الصوت", "افتح الصوت", "الغاء الكتم", "unmute").any(text::contains)) return SahabCommand.MediaControl(SahabCommand.MediaAction.UNMUTE)
        if (listOf("اوقف الفيديو", "وقف الفيديو", "ايقاف الفيديو", "وقف التشغيل", "اوقف التشغيل", "pause").any { text == it || text.startsWith(it + " ") }) return SahabCommand.MediaControl(SahabCommand.MediaAction.PAUSE)
        if (listOf("شغل الفيديو", "استأنف الفيديو", "استأنف", "استانف الفيديو", "استانف", "اكمل الفيديو", "اكمل التشغيل", "تابع الفيديو", "play").any { text == it || text.startsWith(it + " ") }) return SahabCommand.MediaControl(SahabCommand.MediaAction.PLAY)

        val openVerb = listOf("افتح", "فتح", "شغل", "روح", "اذهب", "ودني", "وديني", "خذني", "دخلني", "ادخل", "انتقل", "روحلي").any { text.startsWith(it + " ") || text == it }
        val mentionsChatApp = listOf(
            "chatgpt", "chat gpt", "شات جي بي تي", "شات جيبتي",
            "شات جيب تي", "جي بي تي", "جيبتي", "جيبيتي",
            "شات", "الشات"
        ).any(text::contains)
        val mentionsTermux = listOf("termux", "ترمكس", "تيرمكس", "تيرمكس").any(text::contains)
        if (openVerb && mentionsChatApp && mentionsTermux) {
            return SahabCommand.OpenChatGPTAndTermux
        }

        val explicitChatGptAliases = listOf(
            "chatgpt", "chat gpt", "شات جي بي تي", "شات جيبتي",
            "شات جيب تي", "جي بي تي", "جيبتي", "جيبيتي"
        )
        if (openVerb && explicitChatGptAliases.any(text::contains)) return SahabCommand.OpenChatGPT

        val genericChatAliases = listOf("شات", "الشات", "يا سمسم", "ياسمسم")
        if (openVerb && genericChatAliases.any(text::contains)) return SahabCommand.OpenChatGPT

        if (listOf(
            "اضغط ارسال", "اضغط زر الارسال", "اضغط زر الإرسال", "اضغط على ارسال",
            "انقر ارسال", "اكبس ارسال"
        ).any(text::contains)) return SahabCommand.SendMessage

        if (listOf("ارسل", "ارسلها", "ارسال", "ابعث", "ابعثها", "ابعت", "ابعتها", "بعت", "ودي الرسالة", "ارسل الرسالة", "ابعث الرسالة").any { text == it || text.startsWith("$it ") }) return SahabCommand.SendMessage

        val callMatch = Regex("^(?:اتصل|كلم|دق)\\s+(?:على|علي|ب|بال)?\\s*(.+)$").find(text)
        if (callMatch != null) {
            val name = callMatch.groupValues[1].trim()
            if (name.isNotBlank()) return SahabCommand.CallContact(name)
        }

        if (listOf("اقرا النتائج", "اقرأ النتائج", "اقرا عناصر النتائج", "ما هي النتائج", "اقرأ الخيارات").any(text::contains)) return SahabCommand.ReadResults
        if (listOf("اقرا الشاشة", "اقرا لي الشاشة", "ماذا على الشاشة", "اقرا الصفحة").any(text::contains)) return SahabCommand.ReadScreen

        val typeMatch = Regex("^(?:اكتب(?:\\s+لي)?|املي|امل|دون|سجل نص)\\s+(.+)$").find(text)
        if (typeMatch != null && typeMatch.groupValues[1].isNotBlank()) {
            val rawTypeMatch = Regex("^(?:اكتب(?:\\s+لي)?|املي|امل|دون|سجل نص)\\s+(.+)$").find(raw.trim())
            val requestedText = rawTypeMatch?.groupValues?.get(1)?.trim()
                ?: typeMatch.groupValues[1].trim()
            val cleanText = removeEmoji(requestedText)
            if (cleanText.isNotBlank()) return SahabCommand.TypeText(cleanText)
            return SahabCommand.Unknown
        }

        VoiceScreenTargetCommandParser.parse(text)?.let { return it }

        val brightnessMentioned = listOf("اضاءة", "الاضاءة", "سطوع", "السطوع", "النور", "نور", "بالمية", "بالمائه", "بالمئة", "بالمئه", "بالمائة", "في الميه", "في المئة").any(text::contains)
        if (brightnessMentioned) {
            val number = VoiceCommandNumberParser.extract(text)
            if (number != null) return SahabCommand.Brightness(number.coerceIn(BrightnessPolicy.MIN_PERCENT, BrightnessPolicy.MAX_PERCENT))
            if (listOf("ارفع", "زيد", "علي", "زود").any(text::contains)) return SahabCommand.BrightnessAdjust(1)
            if (listOf("قلل", "خفف", "خفض", "وطي", "نزل").any(text::contains)) return SahabCommand.BrightnessAdjust(-1)
        }

        if (text.contains("الصوت") || text.contains("صوت")) return SahabCommand.Unknown
        val left = listOf(
            "اسحب يسار", "اسحب لليسار", "اسحب الى اليسار", "اسحب الي اليسار", "اسحب الشاشة يسار",
            "اسحب الشاشة لليسار", "مرر يسار", "مرر لليسار", "مرر الى اليسار", "مرر الي اليسار",
            "حرك الشاشة يسار", "حرك الشاشة لليسار", "انتقل يسار", "swipe left",
            "scroll left", "move left"
        ).any { text == it || text.startsWith(it + " ") }
        val right = listOf(
            "اسحب يمين", "اسحب لليمين", "اسحب الى اليمين", "اسحب الي اليمين", "اسحب الشاشة يمين",
            "اسحب الشاشة لليمين", "مرر يمين", "مرر لليمين", "مرر الى اليمين", "مرر الي اليمين",
            "حرك الشاشة يمين", "حرك الشاشة لليمين", "انتقل يمين", "swipe right",
            "scroll right", "move right"
        ).any { text == it || text.startsWith(it + " ") }
        if (left || right) {
            val amount = VoiceCommandNumberParser.extract(text) ?: when {
                text.contains("عدة مرات") -> 3
                text.contains("كثير") || text.contains("بعيد") -> 2
                else -> 1
            }
            val fraction = when {
                listOf("ربع سحبة", "ربع الشاشة", "ربع الصفحة").any(text::contains) -> 0.25f
                listOf("نص سحبة", "نصف سحبة", "نص الشاشة", "نصف الشاشة").any(text::contains) -> 0.50f
                listOf("سحبة كاملة", "كامل الشاشة").any(text::contains) -> 0.85f
                listOf("شوي", "قليلا", "قليل").any(text::contains) -> 0.25f
                else -> 0.65f
            }
            return SahabCommand.Scroll(
                if (left) SahabCommand.Direction.LEFT else SahabCommand.Direction.RIGHT,
                amount.coerceIn(1, 10),
                fraction
            )
        }
        val up = listOf("اطلع", "اصعد", "فوق", "للاعلي", "للفوق", "اعلى", "اسحب فوق", "اسحب للاعلى", "اسحب الى فوق", "حرك الشاشة للاعلى", "مرر فوق", "مرر للاعلى", "مرر للاعلي", "اصعد صفحة", "اصعد صفحه", "ارفع الصفحة", "ارفع صفحه", "ارفع", "رفع", "طلع فوق", "فوق شوي", "اطلع شوي", "اصعد شوي", "ارفع شوي", "حرك لفوق", "اسحب لفوق", "لفوق", "فوق قليلا", "روح فوق", "طلعني فوق", "scroll up", "scroll to top").any { text == it || text.startsWith(it + " ") }
        val down = listOf("انزل", "نزل", "تحت", "للاسفل", "اسفل", "اسحب تحت", "اسحب للاسفل", "اسحب الى تحت", "حرك الشاشة للاسفل", "مرر لاسفل", "انزل صفحة", "انزل صفحه", "نزل صفحة", "نزل صفحه", "تحت شوي", "انزل شوي", "نزل شوي", "انزل قليلا", "حرك لتحت", "اسحب لتحت", "لتحت", "روح تحت", "نزلني تحت", "scroll down", "scroll to bottom").any { text == it || text.startsWith(it + " ") }
        if (up || down) {
            val amount = VoiceCommandNumberParser.extract(text) ?: when {
                text.contains("عدة مرات") -> 3
                text.contains("كثير") || text.contains("بعيد") -> 2
                else -> 1
            }
            val fraction = when {
                listOf("ربع سحبة", "ربع الشاشة", "ربع الصفحة").any(text::contains) -> 0.25f
                listOf("نص سحبة", "نصف سحبة", "نص الشاشة", "نصف الشاشة", "نص الصفحة").any(text::contains) -> 0.50f
                listOf("سحبة كاملة", "كامل الشاشة", "صفحة كاملة").any(text::contains) -> 0.85f
                listOf("شوي", "قليلا", "قليل").any(text::contains) -> 0.25f
                else -> 0.65f
            }
            return SahabCommand.Scroll(if (up) SahabCommand.Direction.UP else SahabCommand.Direction.DOWN,
                amount.coerceIn(1, 10), fraction)
        }
        if (listOf("معادلة", "قانون", "اشرح", "ما هي", "ماهي", "احسب", "سرعة الضوء", "التصبن", "التصوبن", "الحروف", "الحرف", "الابجدية", "الهجاء", "تعلم الحروف", "علمني الحروف").any(text::contains)) {
            return SahabCommand.AcademicQuestion(raw.trim())
        }

        // Fuzzy matching is a final fallback only: all existing domain-specific
        // rules keep precedence, and the matcher rejects long/payload sentences.
        VoiceCommandFuzzyMatcher.match(raw)?.let { return it }
        return SahabCommand.Unknown
    }

    internal fun removeEmoji(value: String): String = ArabicEmojiSanitizer.removeEmoji(value)

    private fun normalize(raw: String): String =
        ArabicCommandVocabulary.normalize(raw)
}
