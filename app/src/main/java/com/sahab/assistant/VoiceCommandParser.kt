package com.sahab.assistant

/**
 * Unified parsing result. Keeps rule diagnostics and confidence available
 * to a future LLM resolver without changing existing command consumers.
 */
data class ParseResult(
    val command: SahabCommand,
    val confidence: Float,
    val source: Source,
    val matchedRule: String? = null,
    val consumedSpan: String? = null,
    val reason: String? = null
) {
    enum class Source { RULE, LLM, HYBRID, UNKNOWN }

    val isConfident: Boolean get() = confidence >= 0.75f
    val needsLlmFallback: Boolean get() = command is SahabCommand.Unknown || confidence < 0.75f
}

sealed class SahabCommand {
    data class Scroll(val direction: Direction, val steps: Int, val fraction: Float = 0.65f) : SahabCommand()
    data class Brightness(val percent: Int) : SahabCommand()
    data class BrightnessAdjust(val delta: Int) : SahabCommand()
    data class Tap(val target: String) : SahabCommand()
    data object TapReference : SahabCommand()
    data class LongPress(val target: String) : SahabCommand()
    data class Drag(val source: String, val destination: String) : SahabCommand()
    data object DismissKeyboard : SahabCommand()
    data object CopySelection : SahabCommand()
    data object PasteIntoField : SahabCommand()
    data object SelectAllText : SahabCommand()
    data object DeletePreviousWord : SahabCommand()
    data object DeleteSelection : SahabCommand()
    data object DeleteAllText : SahabCommand()
    data object InsertNewLine : SahabCommand()
    data object UndoTextEdit : SahabCommand()
    data class ReplaceText(val oldText: String, val newText: String) : SahabCommand()
    data class SelectTextRange(val startText: String, val endText: String) : SahabCommand()
    data class TapOrdinal(val index: Int) : SahabCommand()
    data class TypeText(val text: String) : SahabCommand()
    data object SendMessage : SahabCommand()
    data object ReadScreen : SahabCommand()
    data object ReadResults : SahabCommand()
    data object BrightnessUp : SahabCommand()
    data object BrightnessDown : SahabCommand()
    data object OpenChatGPT : SahabCommand()
    data object StartQuestionCapture : SahabCommand()
    data object ImportQuestionImage : SahabCommand()
    data object StopQuestionCapture : SahabCommand()
    data class MediaControl(val action: MediaAction) : SahabCommand()
    data class PlayMusic(val query: String, val provider: MusicProvider = MusicProvider.AUTO) : SahabCommand()
    enum class MusicProvider { AUTO, YOUTUBE_MUSIC, SPOTIFY }
    enum class MediaAction { PLAY, PAUSE, MUTE, UNMUTE }
    data class CallContact(val name: String) : SahabCommand()
    data object StartDictation : SahabCommand()
    data object StopDictation : SahabCommand()
    data object CancelTask : SahabCommand()
    data object StopListening : SahabCommand()
    data object ReturnToPreviousApp : SahabCommand()
    data class Navigate(val action: Navigation) : SahabCommand()
    data class SystemStatus(val kind: Kind) : SahabCommand() { enum class Kind { BATTERY, TIME } }
    data object ShowLearningSummary : SahabCommand()
    data object ClearLearningMemory : SahabCommand()
    data object ShowDiagnostics : SahabCommand()
    data object ClearDiagnostics : SahabCommand()
    data class AcademicQuestion(val query: String) : SahabCommand()
    enum class Navigation { HOME, BACK, RECENTS }
    data object Unknown : SahabCommand()
    enum class Direction { UP, DOWN }
}

object VoiceCommandParser {
    private val numberWords = mapOf(
        "صفر" to 0, "واحد" to 1, "واحدة" to 1, "احد" to 1, "احدى" to 1,
        "اثنين" to 2, "اثنان" to 2, "اثنتين" to 2, "اثنتان" to 2, "ثنين" to 2, "تنين" to 2, "صفحتين" to 2, "صفحتان" to 2,
        "ثلاثة" to 3, "ثلاث" to 3, "اربعة" to 4, "اربع" to 4,
        "خمسة" to 5, "خمس" to 5, "ستة" to 6, "ست" to 6,
        "سبعة" to 7, "سبع" to 7, "ثمانية" to 8, "ثمان" to 8,
        "تسعة" to 9, "تسع" to 9, "عشرة" to 10, "عشر" to 10
    )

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
        val text = normalize(raw)
        if (text.isBlank()) return SahabCommand.Unknown

        if (listOf("انهاء وضع الاسئلة", "انهاء وضع التصوير", "اوقف وضع الاسئلة", "اغلق وضع الكاميرا", "انهاء وضع الغش").any(text::contains)) return SahabCommand.StopQuestionCapture
        if (listOf("انسخ نص الصورة", "حلل الصورة", "اختر صورة", "اختار صورة", "استورد صورة").any { text == it || text.startsWith(it + " ") }) return SahabCommand.ImportQuestionImage
        if (listOf("وضعية الغش", "وضع الغش", "افتح الكاميرا", "شغل الكاميرا", "انسخ الاسئلة", "انسخ الاسئله", "صور الاسئلة", "صور الاسئله", "السؤال التالي", "الصفحة التالية").any(text::contains)) return SahabCommand.StartQuestionCapture

        if (listOf("توقف عن الاستماع", "وقف الاستماع", "اسكت يا سحاب", "ايقاف الاستماع", "وقف سحاب", "stop listening").any(text::contains)) return SahabCommand.StopListening
        if (listOf("الغ المهمة", "الغ الطلب", "وقف المهمة", "اوقف المهمة", "تراجع عن المهمة", "الغ الامر").any(text::contains)) return SahabCommand.CancelTask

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
        if (listOf("اخف لوحة المفاتيح", "اخفي لوحة المفاتيح", "اغلق لوحة المفاتيح", "سكر الكيبورد", "اخف الكيبورد", "dismiss keyboard").any { text == it || text.contains(it) }) return SahabCommand.DismissKeyboard
        if (listOf("حدد الكل", "حدد النص كله", "اختار الكل", "select all").any { text == it || text.contains(it) }) return SahabCommand.SelectAllText
        if (listOf("احذف الكلمة السابقة", "امسح الكلمة السابقة", "امسح اخر كلمة", "احذف اخر كلمة", "احذف آخر كلمة").any { text == it || text.contains(it) }) return SahabCommand.DeletePreviousWord
        if (listOf("احذف المحدد", "امسح المحدد", "احذف النص المحدد", "امسح النص المحدد").any { text == it || text.contains(it) }) return SahabCommand.DeleteSelection
        if (listOf("امسح النص كله", "احذف النص كله", "امسح كل النص", "افرغ الحقل", "افرغ النص").any { text == it || text.contains(it) }) return SahabCommand.DeleteAllText
        if (listOf("سطر جديد", "انزل سطر", "ابدأ سطر جديد", "ابدا سطر جديد", "انتقل لسطر جديد").any { text == it || text.contains(it) }) return SahabCommand.InsertNewLine
        if (listOf("تراجع عن اخر تعديل", "تراجع عن آخر تعديل", "تراجع عن الكتابة", "undo").any { text == it || text == "تراجع" }) return SahabCommand.UndoTextEdit
        val replaceMatch = Regex("^(?:استبدل|بدل)(?:\\s+كلمة)?\\s+(.+?)\\s+(?:بـ|ب|بدلا\\s+من)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw.trim())
        if (replaceMatch != null) {
            val oldText = removeEmoji(replaceMatch.groupValues[1].trim())
            val newText = removeEmoji(replaceMatch.groupValues[2].trim())
            if (oldText.isNotBlank() && newText.isNotBlank()) return SahabCommand.ReplaceText(oldText, newText)
        }
        val selectionRange = Regex("^(?:حدد|ظلل|ظلّل)\\s+من\\s+(.+?)\\s+(?:الى|الي)\\s+(.+)$").find(text)
        if (selectionRange != null) return SahabCommand.SelectTextRange(
            selectionRange.groupValues[1].trim(), selectionRange.groupValues[2].trim()
        )
        if (listOf("انسخ المحدد", "انسخ", "copy").any { text == it || text.startsWith(it + " ") }) return SahabCommand.CopySelection
        if (listOf("الصق النص", "الصق", "لصق", "paste").any { text == it || text.startsWith(it + " ") }) return SahabCommand.PasteIntoField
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
        if (listOf("ابدأ الاملاء", "ابدا الاملاء", "شغل الاملاء", "فعل الاملاء", "خليني املي", "خلني املي", "ابدأ الكتابة الصوتية", "ابدا الكتابة الصوتية", "ادخل وضع الاملاء", "وضع الاملاء").any(text::contains)) return SahabCommand.StartDictation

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
            "سبوتيفاي", "spotify", "يوتيوب ميوزك", "youtube music"
        ).any(text::contains)
        if (musicVerb != null && mentionsMusic) {
            val provider = when {
                listOf("سبوتيفاي", "spotify").any(text::contains) ->
                    SahabCommand.MusicProvider.SPOTIFY
                listOf("يوتيوب ميوزك", "youtube music").any(text::contains) ->
                    SahabCommand.MusicProvider.YOUTUBE_MUSIC
                else -> SahabCommand.MusicProvider.AUTO
            }
            val query = text.removePrefix("$musicVerb ")
                .replace(Regex("^(?:لي\\s+)?(?:اغنية|اغاني|موسيقى|ميوزك|song|songs|music)\\s*"), "")
                .replace(Regex("\\s+(?:(?:على|في)\\s+)?(?:سبوتيفاي|spotify|يوتيوب ميوزك|youtube music)$"), "")
                .replace(Regex("^(?:سبوتيفاي|spotify|يوتيوب ميوزك|youtube music)$"), "")
                .trim()
            if (query.isNotBlank()) return SahabCommand.PlayMusic(query, provider)
        }

        if (listOf("اكتم الصوت", "كتم الصوت", "اسكت الفيديو", "mute").any(text::contains)) return SahabCommand.MediaControl(SahabCommand.MediaAction.MUTE)
        if (listOf("الغاء كتم الصوت", "افتح الصوت", "الغاء الكتم", "unmute").any(text::contains)) return SahabCommand.MediaControl(SahabCommand.MediaAction.UNMUTE)
        if (listOf("اوقف الفيديو", "وقف الفيديو", "ايقاف الفيديو", "وقف التشغيل", "اوقف التشغيل", "pause").any { text == it || text.startsWith(it + " ") }) return SahabCommand.MediaControl(SahabCommand.MediaAction.PAUSE)
        if (listOf("شغل الفيديو", "استأنف الفيديو", "استأنف", "استانف الفيديو", "استانف", "اكمل الفيديو", "اكمل التشغيل", "تابع الفيديو", "play").any { text == it || text.startsWith(it + " ") }) return SahabCommand.MediaControl(SahabCommand.MediaAction.PLAY)

        val openVerb = listOf("افتح", "فتح", "شغل", "روح", "اذهب", "ودني", "وديني", "خذني", "دخلني", "ادخل", "انتقل", "روحلي").any { text.startsWith(it + " ") || text == it }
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

        val dragMatch = Regex("^(?:اسحب|انقل|حرك)\\s+من\\s+(.+?)\\s+(?:الى|الي)\\s+(.+)$").find(text)
        if (dragMatch != null) {
            return SahabCommand.Drag(dragMatch.groupValues[1].trim(), dragMatch.groupValues[2].trim())
        }

        val longPressMatch = Regex("^(?:اضغط مطولا|اضغط مطول|اضغط باستمرار|اكبس مطول)(?:\\s+(?:على|علي))?\\s+(.+)$").find(text)
        if (longPressMatch != null && longPressMatch.groupValues[1].isNotBlank()) {
            return SahabCommand.LongPress(longPressMatch.groupValues[1].trim())
        }

        if (Regex("^(?:اضغط|اكبس|انقر|افتح|اختار|اختر)(?:\\s+(?:على|علي))?\\s+(?:هذا|هذه|ذلك|تلك|هذي|هاذا|هذيك|هذا العنصر|العنصر السابق)$").matches(text)) {
            return SahabCommand.TapReference
        }

        val ordinalTap = Regex("^(?:اضغط|اكبس|انقر|اختار|اختر|افتح)(?:\\s+(?:على|علي))?\\s+(?:(?:ال)?(?:نتيجة|نتيجه|عنصر|خيار)\\s+)?(?:ال)?(اول|اولى|اولي|ثاني|ثانيه|ثانية|ثالث|ثالثه|ثالثة|رابع|رابعه|رابعة)(?:\\s+(?:نتيجة|عنصر|خيار))?$").find(text)
        if (ordinalTap != null) {
            val index = when (ordinalTap.groupValues[1]) {
                "اول", "اولى", "اولي" -> 0
                "ثاني", "ثانيه", "ثانية" -> 1
                "ثالث", "ثالثه", "ثالثة" -> 2
                else -> 3
            }
            return SahabCommand.TapOrdinal(index)
        }

        val tapMatch = Regex("^(?:اضغط|اكبس|انقر)(?:\\s+(?:على|علي))?\\s+(.+)$").find(text)
        if (tapMatch != null && tapMatch.groupValues[1].isNotBlank()) return SahabCommand.Tap(tapMatch.groupValues[1].trim())

        val brightnessMentioned = listOf("اضاءة", "الاضاءة", "سطوع", "السطوع", "النور", "نور", "بالمية", "بالمائه", "بالمئة", "بالمئه", "بالمائة", "في الميه", "في المئة").any(text::contains)
        if (brightnessMentioned) {
            val number = extractNumber(text)
            if (number != null) return SahabCommand.Brightness(number.coerceIn(BrightnessPolicy.MIN_PERCENT, BrightnessPolicy.MAX_PERCENT))
            if (listOf("ارفع", "زيد", "علي", "زود").any(text::contains)) return SahabCommand.BrightnessAdjust(1)
            if (listOf("قلل", "خفف", "خفض", "وطي", "نزل").any(text::contains)) return SahabCommand.BrightnessAdjust(-1)
        }

        if (text.contains("الصوت") || text.contains("صوت")) return SahabCommand.Unknown
        val up = listOf("اطلع", "اصعد", "فوق", "للاعلي", "للفوق", "اعلى", "اسحب فوق", "اسحب للاعلى", "اسحب الى فوق", "حرك الشاشة للاعلى", "مرر فوق", "مرر للاعلى", "مرر للاعلي", "اصعد صفحة", "اصعد صفحه", "ارفع الصفحة", "ارفع صفحه", "ارفع", "رفع", "طلع فوق", "فوق شوي", "اطلع شوي", "اصعد شوي", "ارفع شوي", "حرك لفوق", "اسحب لفوق", "لفوق", "فوق قليلا", "روح فوق", "طلعني فوق", "scroll up", "scroll to top").any { text == it || text.startsWith(it + " ") }
        val down = listOf("انزل", "نزل", "تحت", "للاسفل", "اسفل", "اسحب تحت", "اسحب للاسفل", "اسحب الى تحت", "حرك الشاشة للاسفل", "مرر لاسفل", "انزل صفحة", "انزل صفحه", "نزل صفحة", "نزل صفحه", "تحت شوي", "انزل شوي", "نزل شوي", "انزل قليلا", "حرك لتحت", "اسحب لتحت", "لتحت", "روح تحت", "نزلني تحت", "scroll down", "scroll to bottom").any { text == it || text.startsWith(it + " ") }
        if (up || down) {
            val amount = extractNumber(text) ?: when {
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
        if (listOf("معادلة", "قانون", "اشرح", "ما هي", "ماهي", "احسب", "سرعة الضوء", "التصبن", "التصوبن").any(text::contains)) {
            return SahabCommand.AcademicQuestion(raw.trim())
        }
        return SahabCommand.Unknown
    }

    internal fun removeEmoji(value: String): String {
        val result = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val codePoint = value.codePointAt(index)
            val nextIndex = index + Character.charCount(codePoint)

            // Keycap emoji are built from ordinary digits/#/* plus an optional
            // variation selector and U+20E3. Remove the whole grapheme, not its digit.
            if (isKeycapBase(codePoint)) {
                var markerIndex = nextIndex
                if (markerIndex < value.length && value.codePointAt(markerIndex) == 0xFE0F) {
                    markerIndex += Character.charCount(0xFE0F)
                }
                if (markerIndex < value.length && value.codePointAt(markerIndex) == 0x20E3) {
                    index = markerIndex + Character.charCount(0x20E3)
                    continue
                }
            }

            if (isEmojiCodePoint(codePoint)) {
                index = nextIndex
                // Consume selectors, skin tones, tag characters and ZWJ-linked
                // emoji as one sequence so no fragments of a composite remain.
                while (index < value.length) {
                    val current = value.codePointAt(index)
                    // Skin-tone modifiers are consumed here as part of a preceding
                    // emoji sequence, and filtered below if encountered independently.
                    if (current == 0xFE0E || current == 0xFE0F ||
                        current in 0x1F3FB..0x1F3FF || current in 0xE0020..0xE007F) {
                        index += Character.charCount(current)
                        continue
                    }
                    if (current == 0x200D) {
                        index += Character.charCount(current)
                        if (index < value.length) {
                            val joined = value.codePointAt(index)
                            index += Character.charCount(joined)
                            continue
                        }
                    }
                    break
                }
                continue
            }

            // These are only meaningful as parts of emoji sequences.
            if (codePoint == 0x200D || codePoint == 0x20E3 ||
                codePoint in 0xFE00..0xFE0F || codePoint in 0xE0020..0xE007F ||
                codePoint in 0x1F3FB..0x1F3FF) {
                index = nextIndex
                continue
            }

            result.appendCodePoint(codePoint)
            index = nextIndex
        }
        return result.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun isKeycapBase(codePoint: Int): Boolean =
        codePoint in '0'.code..'9'.code || codePoint == '#'.code || codePoint == '*'.code

    private fun isEmojiCodePoint(codePoint: Int): Boolean =
        codePoint in 0x1F000..0x1FAFF ||
            codePoint in 0x1FC00..0x1FFFD ||
            codePoint in 0x2600..0x27BF ||
            codePoint in 0x2300..0x23FF ||
            codePoint in 0x1F1E6..0x1F1FF ||
            codePoint == 0x00A9 || codePoint == 0x00AE ||
            codePoint == 0x203C || codePoint == 0x2049 ||
            codePoint == 0x2122 || codePoint == 0x2139 ||
            codePoint == 0x3030 || codePoint == 0x303D ||
            codePoint == 0x3297 || codePoint == 0x3299

    private fun extractNumber(text: String): Int? {
        Regex("\\d{1,3}").find(text)?.value?.toIntOrNull()?.let { return it }
        return text.split(' ').firstNotNullOfOrNull { numberWords[it] }
    }

    private fun normalize(raw: String): String =
        ArabicCommandVocabulary.normalize(raw)
}
