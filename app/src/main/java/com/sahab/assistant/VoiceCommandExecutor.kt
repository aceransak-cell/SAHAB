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
                val pendingText = SahabAccessibilityService.readFocusedFieldText()
                    .orEmpty().trim()
                if (targetPackage.isBlank() || pendingText.isBlank()) {
                    saveStatus("لم أرسل شيئاً؛ يجب أن يكون هناك نص غير فارغ داخل حقل كتابة نشط.")
                    return
                }

                val sendKey = "SEND|$targetPackage|$pendingText"
                if (!RecentActionGuard.allow(sendKey, windowMillis = 1800L)) {
                    saveStatus("تجاهلت تكرار أمر الإرسال خلال لحظات قليلة.")
                    return
                }

                val beforeSignature = SahabAccessibilityService.currentScreenSignature()
                val accepted = SahabAccessibilityService.sendMessage()
                SahabDiagnostics.record(context, "EXPLICIT_SEND", accepted)
                if (!accepted) {
                    saveStatus("لم أضغط أي زر؛ لم أجد زر إرسال واحداً واضحاً مع بقاء حقل الكتابة نشطاً.")
                    return
                }

                saveStatus("نفذت ضغطة الإرسال مرة واحدة بناءً على طلبك. أتحقق من ظهور الرسالة...")
                handler.postDelayed({
                    val sameApp = SahabAccessibilityService.currentPackage() == targetPackage
                    val afterSignature = SahabAccessibilityService.currentScreenSignature()
                    val signatureChanged = afterSignature != null &&
                        afterSignature != beforeSignature
                    val textVisible = sameApp &&
                        SahabAccessibilityService.screenContainsText(pendingText)
                    val verified = sameApp && signatureChanged && textVisible
                    SahabDiagnostics.record(context, "EXPLICIT_SEND_VERIFIED", verified)
                    saveStatus(
                        if (verified) "تم الإرسال وظهر النص في شاشة التطبيق."
                        else "نُفذت ضغطة الإرسال مرة واحدة، لكن تعذر التحقق من ظهور الرسالة. راجع التطبيق؛ لن أعيد الإرسال تلقائياً."
                    )
                }, 900L)
            }
            SahabCommand.OpenChatGPTAndTermux -> openChatGPTAndTermux()
            is SahabCommand.MediaControl -> {
                val ok = SahabAccessibilityService.controlMedia(command.action)
                val label = when (command.action) {
                    SahabCommand.MediaAction.PLAY -> "استئناف التشغيل"
                    SahabCommand.MediaAction.PAUSE -> "إيقاف التشغيل مؤقتاً"
                    SahabCommand.MediaAction.NEXT_TRACK -> "الانتقال إلى المقطع التالي"
                    SahabCommand.MediaAction.PREVIOUS_TRACK -> "العودة إلى المقطع السابق"
                    SahabCommand.MediaAction.MUTE -> "كتم الصوت"
                    SahabCommand.MediaAction.UNMUTE -> "إلغاء كتم الصوت"
                }
                saveStatus(if (ok) "نفذت: $label" else "لم أجد زر التحكم المناسب في التطبيق الحالي.")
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
                    if (opened) "فتحت البحث عن ${command.query} في $provider. اختر النتيجة لبدء التشغيل."
                    else "لم أتمكن من فتح تطبيق موسيقى يدعم البحث عن ${command.query}."
                )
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
                if (SahabAccessibilityService.hasFocusedTextField()) {
                    setDictationMode(true)
                    saveStatus("وضع الإملاء مستمر. تكلم بشكل طبيعي، وسأضيف كلامك إلى الحقل. قل: إنهاء الإملاء لإيقافه.")
                } else {
                    saveStatus("اضغط أولاً على حقل الكتابة، ثم قل: ابدأ الإملاء.")
                }
            }
            SahabCommand.StopDictation -> {
                setDictationMode(false)
                saveStatus("انتهى وضع الإملاء. لن أكتب الكلام العادي بعد الآن.")
            }
            SahabCommand.ReturnToPreviousApp -> {
                val previousPackage = SahabAccessibilityService.previousAppPackage()
                if (previousPackage.isNullOrBlank()) {
                    saveStatus("لا يوجد تطبيق سابق حديث يمكن الرجوع إليه.")
                } else {
                    val matches = AppCatalog.findMatches(context, previousPackage, honorSavedChoice = false)
                    when {
                        matches.isEmpty() -> saveStatus("التطبيق السابق لم يعد متاحاً أو لم يعد ظاهراً في قائمة Android.")
                        matches.size > 1 -> saveStatus("وجدت أكثر من نسخة للتطبيق السابق. اختر النسخة المطلوبة من قائمة التطبيقات المثبتة.")
                        else -> {
                            val opened = AppCatalog.launch(context, matches.single())
                            if (opened == null) {
                                saveStatus("تعذر فتح التطبيق السابق في ملفه الأصلي.")
                            } else {
                                saveStatus("طلبت العودة إلى " + opened.label + " · " + opened.profileLabel + ". أتحقق من ظهوره...")
                                handler.postDelayed({
                                    val verified = SahabAccessibilityService.isPackageForeground(opened.packageName)
                                    SahabDiagnostics.record(context, "RETURN_PREVIOUS_APP", verified)
                                    saveStatus(if (verified) {
                                        "ظهر التطبيق السابق في المقدمة: " + opened.label + "."
                                    } else {
                                        "أرسلت طلب العودة إلى التطبيق السابق، لكن لم أتحقق من ظهوره. لم أفتح تطبيقاً بديلاً."
                                    })
                                }, 1000L)
                            }
                        }
                    }
                }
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
                incrementTaskGeneration()
                taskState.cancel()
                TaskCheckpointStore.clear(context)
                if (isActive()) {
                    setRecognitionResultHandled(false)
                    handler.postDelayed({
                        if (isActive() && !isRecognitionInProgress()) startRecognition()
                    }, 200L)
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
        val packageManager = context.packageManager
        val chatIntent = packageManager.getLaunchIntentForPackage("com.openai.chatgpt")
        val termuxIntent = packageManager.getLaunchIntentForPackage("com.termux")

        if (chatIntent == null || termuxIntent == null) {
            val missing = listOfNotNull(
                "ChatGPT".takeIf { chatIntent == null },
                "Termux".takeIf { termuxIntent == null }
            ).joinToString(" و ")
            saveStatus("لم أتمكن من العثور على التطبيق التالي: $missing. تحقق من تثبيته.")
            return
        }

        try {
            chatIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chatIntent)
        } catch (_: Exception) {
            saveStatus("تعذر فتح ChatGPT؛ لم أبدأ فتح Termux.")
            return
        }

        handler.postDelayed({
            try {
                termuxIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(termuxIntent)
                saveStatus(
                    "فتحت ChatGPT وTermux بالتتابع. لعرضهما معاً، افتح التطبيقات الأخيرة واختر تقسيم الشاشة؛ Android لا يضمن تفعيل التقسيم تلقائياً."
                )
            } catch (_: Exception) {
                saveStatus("تم فتح ChatGPT، لكن تعذر فتح Termux.")
            }
        }, 700L)
    }

    private fun setVolumePercent(percent: Int) {
        val audioManager = context.getSystemService(android.media.AudioManager::class.java)
        val maximum = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
        val normalized = percent.coerceIn(0, 100)
        val target = (maximum * normalized / 100f).toInt().coerceIn(0, maximum)
        try {
            audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, target, android.media.AudioManager.FLAG_SHOW_UI)
            saveStatus("ضبطت مستوى صوت الوسائط إلى ${normalized}٪.")
        } catch (_: SecurityException) {
            saveStatus("منع Android تغيير مستوى صوت الوسائط. استخدم أزرار الصوت في الهاتف.")
        }
    }

    private fun adjustMediaVolume(delta: Int) {
        val audioManager = context.getSystemService(android.media.AudioManager::class.java)
        val direction = if (delta >= 0) android.media.AudioManager.ADJUST_RAISE else android.media.AudioManager.ADJUST_LOWER
        try {
            audioManager.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, direction, android.media.AudioManager.FLAG_SHOW_UI)
            saveStatus(if (delta >= 0) "رفعت صوت الوسائط." else "خفضت صوت الوسائط.")
        } catch (_: SecurityException) {
            saveStatus("منع Android تعديل مستوى صوت الوسائط.")
        }
    }

}
