package com.sahab.assistant

import android.content.Context
import android.content.Intent
import android.os.Handler

/**
 * Dispatches interpreted commands to focused domain controllers and Android actions.
 * Mutable service state is supplied through narrow callbacks.
 */
internal class VoiceCommandExecutor(
    private val context: Context,
    private val handler: Handler,
    private val taskState: TaskExecutionState,
    private val isDictationMode: () -> Boolean,
    private val setDictationMode: (Boolean) -> Unit,
    private val isActive: () -> Boolean,
    private val isRecognitionInProgress: () -> Boolean,
    private val setRecognitionResultHandled: (Boolean) -> Unit,
    private val incrementTaskGeneration: () -> Unit,
    private val saveStatus: (String) -> Unit,
    private val setBrightness: (Int) -> Unit,
    private val adjustBrightness: (Int) -> Unit,
    private val callContact: (String) -> Unit,
    private val launchMusicSearch: (SahabCommand.PlayMusic) -> Boolean,
    private val stopListening: () -> Unit,
    private val startRecognition: () -> Unit
) {

    fun execute(command: SahabCommand, spoken: String) {
        if (isDictationMode() &&
            command !is SahabCommand.StartDictation &&
            command !is SahabCommand.StopDictation &&
            command != SahabCommand.StopListening &&
            !SahabAccessibilityService.hasFocusedTextField()
        ) {
            setDictationMode(false)
            saveStatus("انتهى الإملاء لأن حقل الكتابة لم يعد نشطاً.")
        }
        if (VoiceTextEditingCommandExecutor(context, isDictationMode, saveStatus).execute(command)) return
        if (VoiceCommandScreenInteractionExecutor(context, saveStatus).execute(command)) return
        if (VoiceAppNavigationCommandExecutor(context, handler, saveStatus).execute(command)) return

        when (command) {
            is SahabCommand.Volume -> setVolumePercent(command.percent)
            is SahabCommand.VolumeAdjust -> adjustMediaVolume(command.delta)
            is SahabCommand.Brightness -> setBrightness(command.percent)
            is SahabCommand.BrightnessAdjust -> adjustBrightness(command.delta)
            SahabCommand.BrightnessUp -> adjustBrightness(1)
            SahabCommand.BrightnessDown -> adjustBrightness(-1)
            SahabCommand.SendMessage -> {
                val targetPackage = SahabAccessibilityService.currentPackage().orEmpty()
                val pendingText = SahabAccessibilityService.readFocusedFieldText().orEmpty()
                if (targetPackage.isBlank() || pendingText.isBlank()) {
                    saveStatus("لم أرسل شيئاً؛ يجب أن يكون هناك نص غير فارغ داخل حقل كتابة نشط.")
                    return
                }

                val sendKey = "SEND|$targetPackage|$pendingText"
                if (!RecentActionGuard.allow(sendKey, windowMillis = 1800L)) {
                    saveStatus("تجاهلت تكرار أمر الإرسال خلال لحظات قليلة.")
                    return
                }

                val beforeWindowId = SahabAccessibilityService.currentApplicationWindowId()
                val beforeTextMatchCount =
                    SahabAccessibilityService.visibleTextMatchCount(pendingText)
                val accepted = SahabAccessibilityService.sendMessage(targetPackage, pendingText)
                SahabDiagnostics.record(context, "EXPLICIT_SEND", accepted)
                if (!accepted) {
                    saveStatus("لم أضغط أي زر؛ لم أجد زر إرسال واحداً واضحاً مع بقاء حقل الكتابة نشطاً.")
                    return
                }

                saveStatus("نفذت ضغطة الإرسال مرة واحدة بناءً على طلبك. أتحقق من ظهور الرسالة...")
                val verificationScheduled = handler.postDelayed({
                    val afterPackage = SahabAccessibilityService.currentPackage()
                    val sameApp = afterPackage == targetPackage
                    val afterSignature = SahabAccessibilityService.currentScreenSignature()
                    val afterWindowId = if (sameApp) {
                        SahabAccessibilityService.currentApplicationWindowId()
                    } else {
                        null
                    }
                    val afterTextMatchCount = if (sameApp) {
                        SahabAccessibilityService.visibleTextMatchCount(pendingText)
                    } else {
                        null
                    }
                    val composerCleared = sameApp &&
                        SahabAccessibilityService.readFocusedFieldText().orEmpty().isBlank()
                    val sendVerified = VoiceTaskActionVerifier.messageSendPostconditionVerified(
                        expectedPackage = targetPackage,
                        beforePackage = targetPackage,
                        afterPackage = afterPackage,
                        beforeWindowId = beforeWindowId,
                        afterWindowId = afterWindowId,
                        afterSignature = afterSignature,
                        beforeTextMatchCount = beforeTextMatchCount,
                        afterTextMatchCount = afterTextMatchCount,
                        composerCleared = composerCleared
                    )
                    val verification = VoiceTaskActionVerifier.classify(
                        actionAccepted = true,
                        postconditionVerified = if (sendVerified) true else null,
                        evidenceFresh = afterSignature != null,
                        evidenceSource = if (afterTextMatchCount != null) {
                            ActionEvidenceSource.VISIBLE_SCREEN_TEXT
                        } else {
                            ActionEvidenceSource.NONE
                        },
                        reasonCode = if (sendVerified) {
                            "EXPLICIT_SEND_NEW_MESSAGE_NODE_CONFIRMED"
                        } else if (beforeTextMatchCount == null || afterTextMatchCount == null) {
                            "EXPLICIT_SEND_TEXT_TREE_INCOMPLETE"
                        } else {
                            "EXPLICIT_SEND_NEW_MESSAGE_NODE_NOT_OBSERVED"
                        },
                        action = UniversalInteractionAction.SEND
                    )
                    SahabDiagnostics.record(
                        context,
                        "EXPLICIT_SEND_VERIFIED",
                        verification.isVerifiedSuccess
                    )
                    saveStatus(
                        if (verification.isVerifiedSuccess) "ظهر النص الجديد في المحادثة وأصبح حقل الكتابة فارغاً. هذا يؤكد حالة الواجهة فقط، وليس تسليم الرسالة للطرف الآخر."
                        else "نُفذت ضغطة الإرسال مرة واحدة، لكن تعذر التحقق من ظهور الرسالة. راجع التطبيق؛ لن أعيد الإرسال تلقائياً."
                    )
                }, 900L)
                if (!verificationScheduled) {
                    SahabDiagnostics.record(context, "EXPLICIT_SEND_VERIFIED", false)
                    saveStatus("نفذت ضغطة الإرسال مرة واحدة، لكن تعذر جدولة التحقق من النتيجة. راجع التطبيق؛ لن أعيد الإرسال تلقائياً.")
                }
            }
            SahabCommand.OpenChatGPTAndTermux -> openChatGPTAndTermux()
            is SahabCommand.MediaControl -> {
                val accepted = SahabAccessibilityService.controlMedia(command.action)
                val label = when (command.action) {
                    SahabCommand.MediaAction.PLAY -> "استئناف التشغيل"
                    SahabCommand.MediaAction.PAUSE -> "إيقاف التشغيل مؤقتاً"
                    SahabCommand.MediaAction.NEXT_TRACK -> "الانتقال إلى المقطع التالي"
                    SahabCommand.MediaAction.PREVIOUS_TRACK -> "العودة إلى المقطع السابق"
                    SahabCommand.MediaAction.MUTE -> "كتم الصوت"
                    SahabCommand.MediaAction.UNMUTE -> "إلغاء كتم الصوت"
                }
                val verification = VoiceTaskActionVerifier.classify(
                    actionAccepted = accepted,
                    postconditionVerified = null,
                    evidenceFresh = false,
                    evidenceSource = ActionEvidenceSource.NONE,
                    reasonCode = if (accepted) "MEDIA_CONTROL_STATE_UNCONFIRMED" else "MEDIA_CONTROL_NOT_ACCEPTED",
                    action = UniversalInteractionAction.MEDIA_CONTROL
                )
                SahabDiagnostics.record(context, "MEDIA_CONTROL", verification.isVerifiedSuccess)
                saveStatus(
                    when (verification.outcome) {
                        ActionOutcome.VERIFIED_FAILURE -> "لم أجد زر التحكم المناسب في التطبيق الحالي؛ لم أتمكن من تنفيذ $label."
                        ActionOutcome.AMBIGUOUS -> "ضغطت زر $label، لكن التطبيق لم يقدم دليلاً يؤكد تغير حالة التشغيل."
                        ActionOutcome.VERIFIED_SUCCESS -> "تأكد تنفيذ $label."
                        ActionOutcome.NOT_APPLICABLE -> "تعذر تحديد نتيجة أمر التحكم بالوسائط."
                    }
                )
            }
            is SahabCommand.PlayMusic -> {
                val opened = launchMusicSearch(command)
                val provider = when (command.provider) {
                    SahabCommand.MusicProvider.SPOTIFY -> "Spotify"
                    SahabCommand.MusicProvider.YOUTUBE -> "YouTube"
                    SahabCommand.MusicProvider.YOUTUBE_MUSIC -> "YouTube Music"
                    SahabCommand.MusicProvider.AUTO -> "تطبيق الموسيقى المتاح"
                }
                saveStatus(
                    if (opened) "أرسلت طلب فتح البحث عن ${command.query} في $provider. اختر النتيجة لبدء التشغيل."
                    else "لم أتمكن من فتح تطبيق موسيقى يدعم البحث عن ${command.query}."
                )
            }
            is SahabCommand.SearchWeb -> {
                val provider = ResearchProviderPreferences.current(context)
                val providerLabel = if (provider == ResearchProvider.DEEPSEEK) "DeepSeek" else "Gemini"
                saveStatus("أبحث في الويب عبر $providerLabel عن: ${command.query}")
                val search: ((GeminiSearchClient.Outcome) -> Unit) -> Unit = { callback ->
                    when (provider) {
                        ResearchProvider.GEMINI -> GeminiSearchClient.search(context, command.query, callback)
                        ResearchProvider.DEEPSEEK -> DeepSeekSearchClient.search(context, command.query, callback)
                    }
                }
                search { outcome ->
                    when (outcome) {
                        is GeminiSearchClient.Outcome.Success -> {
                            val shown = GoogleSearchResultNotifications.show(
                                context,
                                command.query,
                                outcome.answer
                            )
                            saveStatus(
                                if (shown) {
                                    "اكتمل البحث عن ${command.query}. أرسلت لك ملخصاً مع ${outcome.answer.sources.size} مصدراً في الإشعار."
                                } else {
                                    "اكتمل البحث، لكن إشعارات سحاب غير متاحة. الملخص: ${outcome.answer.text.take(1200)}"
                                }
                            )
                            SahabDiagnostics.record(context, "WEB_SEARCH", true)
                        }
                        is GeminiSearchClient.Outcome.Failure -> {
                            SahabDiagnostics.record(context, "WEB_SEARCH", false)
                            saveStatus(outcome.message)
                        }
                    }
                }
            }
            SahabCommand.ReadAndSummarizeCurrentArticle -> {
                val currentUrl = SahabAccessibilityService.currentWebUrl()
                val intent = Intent(context, ArticleReaderActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (!currentUrl.isNullOrBlank()) {
                        putExtra(ArticleReaderActivity.EXTRA_URL, currentUrl)
                    }
                }
                try {
                    context.startActivity(intent)
                    saveStatus(
                        if (currentUrl.isNullOrBlank()) {
                            "افتح المقالة في المتصفح أو أدخل رابطها لأبدأ القراءة الكاملة."
                        } else {
                            "بدأت قراءة المقالة من المتصفح. سأنتظر اكتمال المتن قبل التلخيص."
                        }
                    )
                } catch (_: Exception) {
                    saveStatus("تعذر فتح قارئ المقالات داخل سحاب.")
                }
            }
            is SahabCommand.CallContact -> callContact(command.name)
            SahabCommand.StartDictation -> {
                val hasTarget = SahabAccessibilityService.hasFocusedTextField() ||
                    SahabAccessibilityService.focusUniqueEditableField()
                if (hasTarget) {
                    setDictationMode(true)
                    saveStatus("بدأ وضع الكتابة المستمرة. سأضيف كلامك إلى حقل الكتابة المحدد؛ قل: إنهاء الإملاء لإيقافه.")
                } else {
                    saveStatus("لم أبدأ الكتابة: لم أجد حقلاً واحداً واضحاً وآمناً. افتح حقل الكتابة أو أغلق الحقول الإضافية ثم قل: اكتب.")
                }
            }
            SahabCommand.StopDictation -> {
                setDictationMode(false)
                saveStatus("انتهى وضع الإملاء. لن أكتب الكلام العادي بعد الآن.")
            }
            is SahabCommand.SystemStatus -> {
                val answer = when (command.kind) {
                    SahabCommand.SystemStatus.Kind.BATTERY -> SystemStatusHelper.batteryStatus(context)
                    SahabCommand.SystemStatus.Kind.TIME -> SystemStatusHelper.currentTime()
                }
                saveStatus(answer)
            }
            SahabCommand.ShowLearningSummary -> {
                saveStatus(SkillMemory.summary(context))
            }
            SahabCommand.ClearLearningMemory -> {
                SkillMemory.clear(context)
                SahabDiagnostics.record(context, "LEARNING_MEMORY_CLEARED")
                saveStatus("مسحت ذاكرة التعلم المحلية. سيبدأ سحاب جمع أدلة جديدة من الصفر.")
            }
            SahabCommand.ShowDiagnostics -> {
                saveStatus(SahabDiagnostics.recent(context))
            }
            SahabCommand.ClearDiagnostics -> {
                SahabDiagnostics.clear(context)
                saveStatus("مسحت سجل التشخيص المحلي.")
            }
            is SahabCommand.AcademicQuestion -> {
                val answer = AcademicKnowledge.answer(command.query)
                saveStatus(answer)
            }
            SahabCommand.StopListening -> stopListening()
            SahabCommand.CancelTask -> {
                GeminiSearchClient.cancelPendingSearches()
                DeepSeekSearchClient.cancelPendingSearches()
                incrementTaskGeneration()
                taskState.cancel()
                TaskCheckpointStore.clear(context)
                if (isActive()) {
                    setRecognitionResultHandled(false)
                    val restartScheduled = handler.postDelayed({
                        if (isActive() && !isRecognitionInProgress()) startRecognition()
                    }, 200L)
                    if (!restartScheduled) {
                        saveStatus("ألغيت المهمة، لكن تعذر جدولة استئناف الاستماع تلقائياً. أعد تشغيل الاستماع يدوياً.")
                    }
                }
                SahabDiagnostics.record(context, "TASK_CANCELLED")
                saveStatus("ألغيت المهمة الحالية بناءً على طلبك.")
            }
            SahabCommand.Unknown -> {
                if (isDictationMode()) {
                    val ok = SahabAccessibilityService.appendText(spoken)
                    if (!ok) {
                        setDictationMode(false)
                        saveStatus("توقف الإملاء لأن حقل الكتابة لم يعد نشطاً.")
                    } else {
                        saveStatus("تمت إضافة الكلام إلى النص.")
                    }
                }
            }
            else -> Unit
        }
    }

    private fun openChatGPTAndTermux() {
        // Resolve both destinations through the same installed-app catalog used
        // by ordinary app commands. This preserves launcher components and
        // profile identity instead of assuming PackageManager can see both apps.
        val chatMatches = AppCatalog.findMatches(context, "com.openai.chatgpt")
        val termuxMatches = AppCatalog.findMatches(context, "com.termux")
        val chatApp = chatMatches.singleOrNull()
        val termuxApp = termuxMatches.singleOrNull()

        if (chatApp == null || termuxApp == null) {
            val missingOrAmbiguous = buildList {
                if (chatApp == null) add(if (chatMatches.isEmpty()) "ChatGPT غير موجود" else "توجد أكثر من نسخة من ChatGPT")
                if (termuxApp == null) add(if (termuxMatches.isEmpty()) "Termux غير موجود" else "توجد أكثر من نسخة من Termux")
            }.joinToString("، ")
            saveStatus("$missingOrAmbiguous. لم أفتح المتصفح أو تطبيقاً بديلاً.")
            return
        }

        val chatOpened = AppCatalog.launch(context, chatApp)
        if (chatOpened == null) {
            saveStatus("تعذر إرسال طلب فتح ChatGPT من مشغل Android. لم أبدأ فتح Termux.")
            return
        }

        saveStatus("أرسلت طلب فتح ChatGPT عبر قائمة التطبيقات المثبتة. أتحقق من ظهوره...")
        val chatVerificationScheduled = handler.postDelayed({
            if (!SahabAccessibilityService.isPackageForeground(chatApp.packageName)) {
                saveStatus("أرسلت طلب فتح ChatGPT، لكن لم أتحقق من ظهوره في المقدمة؛ لم أبدأ فتح Termux.")
                return@postDelayed
            }

            val termuxOpened = AppCatalog.launch(context, termuxApp)
            if (termuxOpened == null) {
                saveStatus("تحققت من ظهور ChatGPT، لكن تعذر إرسال طلب فتح Termux.")
                return@postDelayed
            }

            saveStatus("ظهر ChatGPT. أرسلت الآن طلب فتح Termux وأتحقق من ظهوره...")
            val termuxVerificationScheduled = handler.postDelayed({
                val termuxForeground = SahabAccessibilityService.isPackageForeground(termuxApp.packageName)
                val verification = VoiceTaskActionVerifier.classify(
                    actionAccepted = true,
                    postconditionVerified = if (termuxForeground) true else null,
                    evidenceFresh = true,
                    evidenceSource = ActionEvidenceSource.FOREGROUND_PACKAGE,
                    reasonCode = if (termuxForeground) "TERMUX_FOREGROUND" else "TERMUX_FOREGROUND_NOT_CONFIRMED",
                    action = UniversalInteractionAction.OPEN_APP
                )
                SahabDiagnostics.record(context, "OPEN_CHATGPT_AND_TERMUX", verification.isVerifiedSuccess)
                saveStatus(
                    if (verification.isVerifiedSuccess) {
                        "تحققت من ظهور ChatGPT أولاً ثم Termux. لعرضهما معاً، افتح التطبيقات الأخيرة واختر تقسيم الشاشة؛ Android لا يضمن تفعيل التقسيم تلقائياً."
                    } else {
                        "تحققت من ظهور ChatGPT، لكن لم أتحقق من ظهور Termux في المقدمة."
                    }
                )
            }, 1000L)
            if (!termuxVerificationScheduled) {
                saveStatus("أرسلت طلب فتح Termux، لكن تعذر جدولة التحقق من ظهوره في المقدمة.")
            }
        }, 700L)
        if (!chatVerificationScheduled) {
            saveStatus("أرسلت طلب فتح ChatGPT، لكن تعذر جدولة التحقق من ظهوره. لم أبدأ فتح Termux.")
        }
    }

    private fun setVolumePercent(percent: Int) {
        val audioManager = context.getSystemService(android.media.AudioManager::class.java)
        val maximum = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
        val normalized = percent.coerceIn(0, 100)
        val target = (maximum * normalized / 100f).toInt().coerceIn(0, maximum)
        try {
            audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, target, android.media.AudioManager.FLAG_SHOW_UI)
            val actual = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
            val actualPercent = (actual * 100f / maximum).toInt()
            saveStatus(
                if (actual == target) "تحققت من ضبط مستوى صوت الوسائط إلى نحو ${actualPercent}٪."
                else "طلبت ضبط الصوت إلى ${normalized}٪، لكن المستوى الفعلي المقروء هو نحو ${actualPercent}٪."
            )
        } catch (_: SecurityException) {
            saveStatus("منع Android تغيير مستوى صوت الوسائط. استخدم أزرار الصوت في الهاتف.")
        }
    }

    private fun adjustMediaVolume(delta: Int) {
        val audioManager = context.getSystemService(android.media.AudioManager::class.java)
        val before = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
        val direction = if (delta >= 0) android.media.AudioManager.ADJUST_RAISE else android.media.AudioManager.ADJUST_LOWER
        try {
            audioManager.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, direction, android.media.AudioManager.FLAG_SHOW_UI)
            val after = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
            saveStatus(
                when {
                    after > before -> "تحققت من رفع مستوى صوت الوسائط."
                    after < before -> "تحققت من خفض مستوى صوت الوسائط."
                    else -> "أرسلت طلب تعديل الصوت، لكن المستوى المقروء لم يتغير."
                }
            )
        } catch (_: SecurityException) {
            saveStatus("منع Android تعديل مستوى صوت الوسائط.")
        }
    }

}
