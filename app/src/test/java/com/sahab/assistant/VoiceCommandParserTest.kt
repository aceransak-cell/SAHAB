package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandParserTest {
    @Test
    fun recognizesQuarterSwipeUp() {
        val command = VoiceCommandParser.parse("اسحب فوق ربع سحبة")
        assertTrue(command is SahabCommand.Scroll)
        command as SahabCommand.Scroll
        assertEquals(SahabCommand.Direction.UP, command.direction)
        assertEquals(0.25f, command.fraction, 0.001f)
    }

    @Test
    fun recognizesHalfSwipeDown() {
        val command = VoiceCommandParser.parse("اسحب تحت نص سحبة")
        assertTrue(command is SahabCommand.Scroll)
        command as SahabCommand.Scroll
        assertEquals(SahabCommand.Direction.DOWN, command.direction)
        assertEquals(0.50f, command.fraction, 0.001f)
    }

    @Test
    fun recognizesDemonstrativeReferencesWithoutGuessingTarget() {
        assertEquals(SahabCommand.TapReference, VoiceCommandParser.parse("افتح هذا"))
        assertEquals(SahabCommand.TapReference, VoiceCommandParser.parse("اضغط على ذلك"))
        assertEquals(SahabCommand.TapReference, VoiceCommandParser.parse("اضغط على هذا"))
        assertEquals(SahabCommand.TapReference, VoiceCommandParser.parse("اختار هذه"))
    }

    @Test
    fun recognizesOrdinalResultSelection() {
        assertEquals(SahabCommand.TapOrdinal(1), VoiceCommandParser.parse("اضغط على النتيجة الثانية"))
        assertEquals(SahabCommand.TapOrdinal(1), VoiceCommandParser.parse("اضغط على النتيجة ثانيه"))
        assertEquals(SahabCommand.TapOrdinal(2), VoiceCommandParser.parse("اضغط على النتيجة الثالثة"))
        assertEquals(SahabCommand.TapOrdinal(3), VoiceCommandParser.parse("اضغط على الخيار الرابعة"))
    }

    @Test
    fun restoresVersionFiveScrollPhrasesAndKeepsSystemNavigation() {
        val up = VoiceCommandParser.parse("اطلع شوي")
        assertTrue(up is SahabCommand.Scroll)
        assertEquals(SahabCommand.Direction.UP, (up as SahabCommand.Scroll).direction)

        val down = VoiceCommandParser.parse("انزل شوي")
        assertTrue(down is SahabCommand.Scroll)
        assertEquals(SahabCommand.Direction.DOWN, (down as SahabCommand.Scroll).direction)

        assertEquals(SahabCommand.Direction.UP,
            (VoiceCommandParser.parse("اصعد") as SahabCommand.Scroll).direction)
        assertEquals(SahabCommand.Direction.DOWN,
            (VoiceCommandParser.parse("نزل") as SahabCommand.Scroll).direction)

        assertEquals(SahabCommand.Navigate(SahabCommand.Navigation.BACK), VoiceCommandParser.parse("ارجع"))
        assertEquals(SahabCommand.Navigate(SahabCommand.Navigation.HOME), VoiceCommandParser.parse("الرئيسية"))
        assertEquals(SahabCommand.Navigate(SahabCommand.Navigation.RECENTS), VoiceCommandParser.parse("افتح التطبيقات"))
    }

    @Test
    fun fuzzyFallbackCorrectsSmallArabicAndEnglishCommandTypos() {
        assertEquals(
            SahabCommand.Navigate(SahabCommand.Navigation.BACK),
            VoiceCommandParser.parse("رجوووع")
        )
        assertEquals(
            SahabCommand.Navigate(SahabCommand.Navigation.BACK),
            VoiceCommandParser.parse("backk")
        )
    }

    @Test
    fun fuzzyFallbackDoesNotTurnLongSentencesIntoActions() {
        assertEquals(
            SahabCommand.Unknown,
            VoiceCommandParser.parse("أريد أن أعود إلى المنزل بعد العمل")
        )
    }

    @Test
    fun recognizesHomeNavigation() {
        assertEquals(
            SahabCommand.Navigate(SahabCommand.Navigation.HOME),
            VoiceCommandParser.parse("افتح الشاشة الرئيسية")
        )
    }

    @Test
    fun recognizesExplicitSendOnly() {
        assertEquals(SahabCommand.SendMessage, VoiceCommandParser.parse("ارسل الرسالة"))
    }

    @Test
    fun recognizesReadResultsCommand() {
        assertEquals(SahabCommand.ReadResults, VoiceCommandParser.parse("اقرأ النتائج"))
    }

    @Test
    fun recognizesTextRangeSelectionWithBothAlefForms() {
        assertEquals(SahabCommand.SelectTextRange("البداية", "النهاية"),
            VoiceCommandParser.parse("حدد من البداية إلى النهاية"))
        assertEquals(SahabCommand.SelectTextRange("البداية", "النهاية"),
            VoiceCommandParser.parse("حدد من البداية الى النهاية"))
    }

    @Test
    fun recognizesDragBetweenNamedElementsWithBothAlefForms() {
        assertEquals(SahabCommand.Drag("الصورة", "المجلد"),
            VoiceCommandParser.parse("اسحب من الصورة إلى المجلد"))
        assertEquals(SahabCommand.Drag("الصورة", "المجلد"),
            VoiceCommandParser.parse("اسحب من الصورة الى المجلد"))
    }

    @Test
    fun recognizesCopyPasteAndSelectAll() {
        assertEquals(SahabCommand.CopySelection, VoiceCommandParser.parse("انسخ النص"))
        assertEquals(SahabCommand.PasteIntoField, VoiceCommandParser.parse("الصق"))
        assertEquals(SahabCommand.SelectAllText, VoiceCommandParser.parse("حدد الكل"))
    }

    @Test
    fun recognizesDedicatedChatGptTermuxCodeBlockCopyWithoutChangingImageCopy() {
        listOf(
            "انسخ أمر ترمكس",
            "انسخ كود ترمكس",
            "انسخ أمر تيرمكس",
            "انسخ الكود من شات جي بي تي",
            "انسخ كود الشات",
            "copy termux command"
        ).forEach { phrase ->
            assertEquals(
                "phrase: $phrase",
                SahabCommand.CopyChatGptCodeBlock,
                VoiceCommandParser.parse(phrase)
            )
        }
        assertEquals(SahabCommand.CopySelection, VoiceCommandParser.parse("انسخ النص"))
        assertEquals(SahabCommand.ImportQuestionImage, VoiceCommandParser.parse("انسخ نص الصورة"))
    }

    @Test
    fun keepsImageImportDistinctFromClipboardCopy() {
        assertEquals(SahabCommand.ImportQuestionImage, VoiceCommandParser.parse("اختر صورة"))
        assertEquals(SahabCommand.ImportQuestionImage, VoiceCommandParser.parse("انسخ نص الصورة"))
        assertEquals(SahabCommand.CopySelection, VoiceCommandParser.parse("انسخ النص"))
    }

    @Test
    fun bareWriteRequestStartsContinuousDictationWithoutRepeatingWritePrefix() {
        listOf("اكتب", "اكتب لي", "خلني اكتب", "ابدأ الكتابة", "شغل الكتابة").forEach { phrase ->
            assertEquals("phrase: $phrase", SahabCommand.StartDictation, VoiceCommandParser.parse(phrase))
        }
        assertEquals(SahabCommand.StopDictation, VoiceCommandParser.parse("انهاء الاملاء"))
        assertEquals(SahabCommand.TypeText("تقريراً عن الطاقة"), VoiceCommandParser.parse("اكتب تقريراً عن الطاقة"))
    }

    @Test
    fun removesEmojiButPreservesExactTypedText() {
        assertEquals(SahabCommand.TypeText("مرحباً بالعالم"), VoiceCommandParser.parse("اكتب مرحباً بالعالم"))
        assertEquals(SahabCommand.TypeText("مرحباً"), VoiceCommandParser.parse("اكتب مرحباً ❤️ 👍🏽"))
    }

    @Test
    fun removesCompositeEmojiWithoutDamagingNumbersOrArabic() {
        assertEquals("اتصل بي على", VoiceCommandParser.removeEmoji("اتصل بي على 1️⃣2️⃣3️⃣"))
        assertEquals("اتصل بي على 123", VoiceCommandParser.removeEmoji("اتصل بي على 123"))
        assertEquals("مرحبا بالعالم", VoiceCommandParser.removeEmoji("مرحبا 👨‍👩‍👧‍👦 بالعالم"))
        assertEquals("تمام", VoiceCommandParser.removeEmoji("تمام 👍🏽"))
        assertEquals("سعره 25$", VoiceCommandParser.removeEmoji("سعره 25$"))
    }

    @Test
    fun recognizesLongPress() {
        assertEquals(SahabCommand.LongPress("الصورة"), VoiceCommandParser.parse("اضغط مطولاً على الصورة"))
        assertEquals(SahabCommand.LongPress("الصورة"), VoiceCommandParser.parse("اضغط باستمرار على الصورة"))
    }

    @Test
    fun specializedTapCommandsTakePrecedenceOverGenericTap() {
        assertEquals(SahabCommand.LongPress("الصورة"), VoiceCommandParser.parse("اضغط مطولاً على الصورة"))
        assertEquals(SahabCommand.TapOrdinal(1), VoiceCommandParser.parse("اضغط على النتيجة الثانية"))
        assertEquals(SahabCommand.TapReference, VoiceCommandParser.parse("اضغط على ذلك"))
        assertEquals(SahabCommand.TapReference, VoiceCommandParser.parse("افتح هذا"))
        assertEquals(SahabCommand.TapReference, VoiceCommandParser.parse("اختار هذه"))
    }

    @Test
    fun recognizesKeyboardDismissal() {
        assertEquals(SahabCommand.DismissKeyboard, VoiceCommandParser.parse("اخف لوحة المفاتيح"))
    }

    @Test
    fun doesNotTreatVolumeAdjustmentAsScrolling() {
        assertEquals(SahabCommand.VolumeAdjust(1), VoiceCommandParser.parse("ارفع الصوت"))
        assertEquals(SahabCommand.VolumeAdjust(-1), VoiceCommandParser.parse("نزل الصوت"))
        assertFalse(VoiceCommandParser.parse("ارفع الصوت") is SahabCommand.Scroll)
        assertFalse(VoiceCommandParser.parse("نزل الصوت") is SahabCommand.Scroll)
    }

    @Test
    fun recognizesBatteryAndTimeQueries() {
        assertEquals(
            SahabCommand.SystemStatus(SahabCommand.SystemStatus.Kind.BATTERY),
            VoiceCommandParser.parse("كم نسبة البطارية")
        )
        assertEquals(
            SahabCommand.SystemStatus(SahabCommand.SystemStatus.Kind.TIME),
            VoiceCommandParser.parse("كم الساعة الآن")
        )
    }

    @Test
    fun recognizesAcademicQuestions() {
        assertEquals("ما معادلة التصبن؟",
            (VoiceCommandParser.parse("ما معادلة التصبن؟") as SahabCommand.AcademicQuestion).query)
        assertTrue(VoiceCommandParser.parse("ما هي سرعة الضوء") is SahabCommand.AcademicQuestion)
    }

    @Test
    fun recognizesContactCallIntent() {
        val command = VoiceCommandParser.parse("اتصل بأحمد")
        assertTrue(command is SahabCommand.CallContact)
        assertEquals("احمد", (command as SahabCommand.CallContact).name)
    }

    @Test
    fun recognizesNaturalTextEditingCommands() {
        assertEquals(SahabCommand.DeletePreviousWord, VoiceCommandParser.parse("احذف الكلمة السابقة"))
        assertEquals(SahabCommand.DeleteSelection, VoiceCommandParser.parse("امسح النص المحدد"))
        assertEquals(SahabCommand.DeleteAllText, VoiceCommandParser.parse("امسح النص كله"))
        assertEquals(SahabCommand.InsertNewLine, VoiceCommandParser.parse("سطر جديد"))
        assertEquals(SahabCommand.UndoTextEdit, VoiceCommandParser.parse("تراجع عن آخر تعديل"))
    }

    @Test
    fun preservesExactReplacementPayload() {
        assertEquals(
            SahabCommand.ReplaceText("السَّلَامُ", "مرحباً بالعالم!"),
            VoiceCommandParser.parse("استبدل كلمة السَّلَامُ بـ مرحباً بالعالم!")
        )
    }

    @Test
    fun recognizesNaturalSmallScrollPhrases() {
        assertEquals(
            SahabCommand.Scroll(SahabCommand.Direction.UP, 1, 0.25f),
            VoiceCommandParser.parse("ارفع شوي")
        )
        assertEquals(
            SahabCommand.Scroll(SahabCommand.Direction.DOWN, 1, 0.25f),
            VoiceCommandParser.parse("نزل شوي")
        )
    }

    @Test
    fun recognizesLocalLearningAndDiagnosticsControls() {
        assertEquals(SahabCommand.ShowLearningSummary, VoiceCommandParser.parse("اعرض ذاكرة التعلم"))
        assertEquals(SahabCommand.ClearLearningMemory, VoiceCommandParser.parse("امسح ذاكرة التعلم"))
        assertEquals(SahabCommand.ShowDiagnostics, VoiceCommandParser.parse("اعرض سجل التشخيص"))
        assertEquals(SahabCommand.ClearDiagnostics, VoiceCommandParser.parse("امسح سجل التشخيص"))
    }
    @Test
    fun recognizesChatGptAndTermuxAppPairAliases() {
        listOf(
            "افتح شات وترمكس معاً",
            "افتح الشات والترمكس مع بعض",
            "شغل ChatGPT وTermux",
            "افتح ChatGPT وTermux"
        ).forEach { phrase ->
            assertEquals(
                "phrase: $phrase",
                SahabCommand.OpenChatGPTAndTermux,
                VoiceCommandParser.parse(phrase)
            )
        }
    }

    @Test
    fun recognizesEnglishNavigationAndListeningCommands() {
        assertEquals(
            SahabCommand.Scroll(SahabCommand.Direction.UP, 1, 0.65f),
            VoiceCommandParser.parse("scroll up")
        )
        assertEquals(
            SahabCommand.Scroll(SahabCommand.Direction.DOWN, 1, 0.65f),
            VoiceCommandParser.parse("scroll down")
        )
        assertEquals(
            SahabCommand.Navigate(SahabCommand.Navigation.BACK),
            VoiceCommandParser.parse("go back")
        )
        assertEquals(
            SahabCommand.Navigate(SahabCommand.Navigation.HOME),
            VoiceCommandParser.parse("go home")
        )
        assertEquals(SahabCommand.StopListening, VoiceCommandParser.parse("stop listening"))
    }

    @Test
    fun routesMusicSearchToTheExplicitRequestedProvider() {
        assertEquals(
            SahabCommand.PlayMusic("فيروز", SahabCommand.MusicProvider.YOUTUBE),
            VoiceCommandParser.parse("شغل أغنية فيروز على يوتيوب")
        )
        assertEquals(
            SahabCommand.PlayMusic("فيروز", SahabCommand.MusicProvider.YOUTUBE_MUSIC),
            VoiceCommandParser.parse("شغل أغنية فيروز على يوتيوب ميوزك")
        )
        assertEquals(
            SahabCommand.PlayMusic("فيروز", SahabCommand.MusicProvider.SPOTIFY),
            VoiceCommandParser.parse("شغل أغنية فيروز على سبوتيفاي")
        )
    }
    @Test
    fun doesNotTreatProviderOnlyLaunchAsTrackSearch() {
        assertTrue(VoiceCommandParser.parse("شغل يوتيوب") !is SahabCommand.PlayMusic)
        assertTrue(VoiceCommandParser.parse("افتح يوتيوب") !is SahabCommand.PlayMusic)
    }
    @Test
    fun recognizesMediaTrackNavigationAndVolumeCommands() {
        assertEquals(SahabCommand.MediaControl(SahabCommand.MediaAction.NEXT_TRACK), VoiceCommandParser.parse("الأغنية التالية"))
        assertEquals(SahabCommand.MediaControl(SahabCommand.MediaAction.PREVIOUS_TRACK), VoiceCommandParser.parse("المقطع السابق"))
        assertEquals(SahabCommand.VolumeAdjust(1), VoiceCommandParser.parse("ارفع الصوت"))
        assertEquals(SahabCommand.VolumeAdjust(-1), VoiceCommandParser.parse("اخفض الصوت"))
        assertEquals(SahabCommand.Volume(50), VoiceCommandParser.parse("اضبط الصوت إلى 50 بالمئة"))
    }
    @Test
    fun recognizesDirectSahabStopPhrasesWithHighestPriority() {
        listOf(
            "توقف يا سحاب",
            "يا سحاب توقف",
            "سحاب توقف",
            "أوقف يا سحاب",
            "يا سحاب اسكت",
            "اسكت يا سحاب",
            "أوقف سحاب",
            "توقف عن العمل",
            "أوقف الاستماع",
            "كفى يا سحاب",
            "يكفي يا سحاب",
            "خلاص يا سحاب",
            "اقفل سحاب",
            "stop listening",
            "stop sahab"
        ).forEach { phrase ->
            assertEquals("phrase: $phrase", SahabCommand.StopListening, VoiceCommandParser.parse(phrase))
        }
    }

    @Test
    fun stopMatcherDoesNotInterceptUnrelatedSentences() {
        assertTrue(VoiceCommandParser.parse("لا توقف يا سحاب حتى أنتهي") != SahabCommand.StopListening)
        assertTrue(VoiceCommandParser.parse("توقف الفيديو") != SahabCommand.StopListening)
        assertTrue(VoiceCommandParser.parse("أريد إيقاف الموسيقى") != SahabCommand.StopListening)
    }

    @Test
    fun brainRoutesStopRequestsBeforeCompoundTaskPlanning() {
        val result = SahabBrain.interpret("توقف يا سحاب")
        assertEquals(SahabIntentDomain.TASK_CONTROL, result.domain)
        assertEquals(SahabCommand.StopListening, result.command)
        assertEquals(null, result.taskPlan)
        assertEquals(1f, result.confidence, 0.001f)
    }

}


class ReturnToPreviousAppCommandTest {
    @org.junit.Test fun recognizesNaturalPreviousAppPhrases() {
        org.junit.Assert.assertEquals(
            SahabCommand.ReturnToPreviousApp,
            VoiceCommandParser.parse("ارجع للتطبيق السابق")
        )
        org.junit.Assert.assertEquals(
            SahabCommand.ReturnToPreviousApp,
            VoiceCommandParser.parse("رجعني للتطبيق اللي كنت فيه")
        )
    }
}


class VoiceCommandParserRegressionTest {
    @Test
    fun brightnessCommandsSupportTheFullZeroThroughHundredPercentRange() {
        assertEquals(SahabCommand.Brightness(0), VoiceCommandParser.parse("اجعل الاضاءة صفر بالمية"))
        assertEquals(SahabCommand.Brightness(3), VoiceCommandParser.parse("سطوع 3 بالمية"))
        assertEquals(SahabCommand.Brightness(15), VoiceCommandParser.parse("الاضاءة 15 بالمية"))
        assertEquals(SahabCommand.Brightness(100), VoiceCommandParser.parse("الاضاءة 100 بالمية"))
        assertEquals(SahabCommand.Brightness(100), VoiceCommandParser.parse("الاضاءة 150 بالمية"))
        assertEquals(0, BrightnessPolicy.clampPercent(0))
        assertEquals(100, BrightnessPolicy.clampPercent(100))
        assertEquals(1, BrightnessPolicy.toSystemValue(0))
    }

    @Test
    fun recognizesExpandedEverydayNavigationPhrases() {
        assertTrue(VoiceCommandParser.parse("ارفع شوي") is SahabCommand.Scroll)
        assertTrue(VoiceCommandParser.parse("طلع فوق") is SahabCommand.Scroll)
        assertTrue(VoiceCommandParser.parse("مرر للاعلى") is SahabCommand.Scroll)
        assertEquals(SahabCommand.Navigate(SahabCommand.Navigation.BACK), VoiceCommandParser.parse("ردني"))
        assertEquals(SahabCommand.SendMessage, VoiceCommandParser.parse("بعت"))
    }

    @Test
    fun supportsThousandsOfPoliteArabicCommandVariants() {
        assertTrue(ArabicCommandVocabulary.generatedPhraseCount >= 1000)
        assertEquals(
            SahabCommand.Scroll(SahabCommand.Direction.UP, 1, 0.25f),
            VoiceCommandParser.parse("لو سمحت يا سحاب ارفع شوي الآن")
        )
        assertEquals(
            SahabCommand.Navigate(SahabCommand.Navigation.BACK),
            VoiceCommandParser.parse("من فضلك ارجع")
        )
        assertTrue(SahabBrain.interpret("لو سمحت يا سحاب افتح لي يوتيوب الآن").taskPlan != null)
    }

    @Test
    fun recognizesFeminineFirstOrdinalAfterNormalization() {
        assertEquals(SahabCommand.TapOrdinal(0), VoiceCommandParser.parse("اضغط على الأولى"))
        assertEquals(SahabCommand.TapOrdinal(0), VoiceCommandParser.parse("اختر الأولى"))
    }

    @Test
    fun recognizesPreviousAppPhrasesWithAlefMaqsura() {
        assertEquals(SahabCommand.ReturnToPreviousApp, VoiceCommandParser.parse("انتقل إلى التطبيق السابق"))
        assertEquals(SahabCommand.ReturnToPreviousApp, VoiceCommandParser.parse("عد إلى التطبيق السابق"))
        assertEquals(SahabCommand.ReturnToPreviousApp, VoiceCommandParser.parse("افتح التطبيق السابق"))
        assertEquals(SahabCommand.ReturnToPreviousApp, VoiceCommandParser.parse("التطبيق السابق"))
    }
}


class VoiceCommandNumberParserTest {
    @Test
    fun extractsArabicNumberWordsAndDigits() {
        assertEquals(3, VoiceCommandNumberParser.extract("ارفع ثلاثة"))
        assertEquals(2, VoiceCommandNumberParser.extract("انزل اثنتين"))
        assertEquals(25, VoiceCommandNumberParser.extract("سطوع 25 بالمية"))
        assertEquals(0, VoiceCommandNumberParser.extract("اضاءة صفر"))
    }

    @Test
    fun ignoresNumbersOutsideSupportedRangeAndUnknownWords() {
        assertEquals(null, VoiceCommandNumberParser.extract("لا يوجد رقم هنا"))
        assertEquals(null, VoiceCommandNumberParser.extract("رقم 1234"))
    }
}


class VoiceScreenTargetCommandParserTest {
    @Test
    fun parsesDragAndLongPressTargets() {
        assertEquals(
            SahabCommand.Drag("الصورة", "المجلد"),
            VoiceScreenTargetCommandParser.parse("اسحب من الصورة الى المجلد")
        )
        assertEquals(
            SahabCommand.LongPress("الصورة"),
            VoiceScreenTargetCommandParser.parse("اضغط مطولا على الصورة")
        )
    }

    @Test
    fun parsesReferenceOrdinalAndNamedTapTargets() {
        assertEquals(
            SahabCommand.TapReference,
            VoiceScreenTargetCommandParser.parse("افتح هذا")
        )
        assertEquals(
            SahabCommand.TapOrdinal(2),
            VoiceScreenTargetCommandParser.parse("اضغط على النتيجة الثالثة")
        )
        assertEquals(
            SahabCommand.Tap("زر الحفظ"),
            VoiceScreenTargetCommandParser.parse("اضغط على زر الحفظ")
        )
    }

    @Test
    fun leavesUnrelatedCommandsUnmatched() {
        assertEquals(null, VoiceScreenTargetCommandParser.parse("ارفع الصوت"))
        assertEquals(null, VoiceScreenTargetCommandParser.parse("افتح يوتيوب"))
    }
}


class HorizontalSwipeCommandTest {
    @Test
    fun recognizesArabicLeftAndRightSwipes() {
        assertEquals(
            SahabCommand.Scroll(SahabCommand.Direction.LEFT, 1, 0.65f),
            VoiceCommandParser.parse("اسحب لليسار")
        )
        assertEquals(
            SahabCommand.Scroll(SahabCommand.Direction.RIGHT, 1, 0.65f),
            VoiceCommandParser.parse("مرر إلى اليمين")
        )
        assertEquals(
            SahabCommand.Scroll(SahabCommand.Direction.LEFT, 1, 0.25f),
            VoiceCommandParser.parse("حرك الشاشة لليسار شوي")
        )
    }

    @Test
    fun recognizesEnglishHorizontalSwipes() {
        assertEquals(
            SahabCommand.Scroll(SahabCommand.Direction.LEFT, 1, 0.65f),
            VoiceCommandParser.parse("swipe left")
        )
        assertEquals(
            SahabCommand.Scroll(SahabCommand.Direction.RIGHT, 1, 0.65f),
            VoiceCommandParser.parse("scroll right")
        )
    }

    @Test
    fun doesNotInterpretBareDirectionsAsGestures() {
        assertEquals(SahabCommand.Unknown, VoiceCommandParser.parse("يمين"))
        assertEquals(SahabCommand.Unknown, VoiceCommandParser.parse("يسار"))
    }
}


class VoiceTextFormattingIntentParserTest {
    @Test
    fun recognizesExplicitArabicAndEnglishFormattingRequests() {
        assertEquals(SahabCommand.FormatText(SahabCommand.TextFormatStyle.BOLD), VoiceCommandParser.parse("اجعل النص عريضاً"))
        assertEquals(SahabCommand.FormatText(SahabCommand.TextFormatStyle.ITALIC), VoiceCommandParser.parse("خلي النص مائل"))
        assertEquals(SahabCommand.FormatText(SahabCommand.TextFormatStyle.UNDERLINE), VoiceCommandParser.parse("ضع خط تحت النص"))
        assertEquals(SahabCommand.FormatText(SahabCommand.TextFormatStyle.STRIKETHROUGH), VoiceCommandParser.parse("اشطب النص"))
        assertEquals(SahabCommand.FormatText(SahabCommand.TextFormatStyle.BOLD), VoiceCommandParser.parse("bold"))
        assertEquals(SahabCommand.FormatText(SahabCommand.TextFormatStyle.ITALIC), VoiceCommandParser.parse("italic"))
    }

    @Test
    fun formattingIntentDoesNotBecomeTypingOrSend() {
        assertFalse(VoiceCommandParser.parse("اجعل النص عريضاً") is SahabCommand.TypeText)
        assertFalse(VoiceCommandParser.parse("اجعل النص عريضاً") == SahabCommand.SendMessage)
        assertEquals(SahabCommand.Unknown, VoiceCommandParser.parse("عريض"))
    }
}

class VoiceCommandFuzzyAmbiguityRegressionTest {
    @Test
    fun rejectsUtteranceEquidistantFromBackAndResumeCommands() {
        assertEquals(SahabCommand.Unknown, VoiceCommandParser.parse("retune"))
    }

    @Test
    fun stillAcceptsUnambiguousExactEnglishFallbackCommands() {
        assertEquals(
            SahabCommand.Navigate(SahabCommand.Navigation.BACK),
            VoiceCommandParser.parse("return")
        )
        assertEquals(
            SahabCommand.MediaControl(SahabCommand.MediaAction.PLAY),
            VoiceCommandParser.parse("resume")
        )
    }
}
