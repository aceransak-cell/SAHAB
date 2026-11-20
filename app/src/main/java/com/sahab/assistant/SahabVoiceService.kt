package com.sahab.assistant

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener

class SahabVoiceService : Service() {
    private var recognizer: SpeechRecognizer? = null
    private var resultSpeaker: TextToSpeech? = null
    private var speechAudioFocusRequest: AudioFocusRequest? = null
    private var speechResumeCallback: (() -> Unit)? = null
    private val speechAudioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS ||
            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        ) {
            handler.post {
                resultSpeaker?.stop()
                speechResumeCallback?.invoke()
            }
        }
    }
    private val handler = Handler(Looper.getMainLooper())
    private var active = false
    private var dictationMode = false
    private var taskRunning = false
    private var taskGeneration = 0L
    private var interruptedTaskNotice: String? = null
    private val taskState = TaskExecutionState()
    private val recognitionLifecycle = RecognitionLifecycle()
    private var recognizerGeneration = 0L
    private var previousSystemVolume: Int? = null
    private var previousNotificationVolume: Int? = null
    private var previousSystemMuted: Boolean? = null
    private var previousNotificationMuted: Boolean? = null
    private val restoreRecognitionBeeps = Runnable { restoreSystemVolume() }
    private var recognitionInProgress = false
    private var recognitionResultHandled = false
    private var usingOnDeviceRecognizer = false
    private var consecutiveRecognitionErrors = 0
    private var lastPartialTranscript = ""
    private val restartRecognition = Runnable {
        if (active && !recognitionInProgress) startRecognition()
    }
    private val recognitionWatchdog = Runnable {
        if (active && recognitionInProgress) {
            recognitionInProgress = false
            recognitionLifecycle.markBackoff()
            saveStatus("تأخر رد خدمة الصوت؛ أعيد تهيئة الاستماع...")
            resetRecognizer()
            scheduleRecognitionRestart(650L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Remove legacy persisted screen labels from releases that cached
        // interactive text for cross-session target matching.
        getSharedPreferences("app_learning_memory", MODE_PRIVATE).edit().clear().apply()
        TaskCheckpointStore.consumeInterrupted(this)?.let { interrupted ->
            interruptedTaskNotice = "انقطعت مهمة سابقة عند الخطوة ${interrupted.step} من ${interrupted.totalSteps}. لم أعد تنفيذ أي خطوة تلقائياً؛ أعد طلب المهمة من البداية بعد مراجعة التطبيق المفتوح."
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_STATUS, interruptedTaskNotice).apply()
        }
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopListening()
                return START_NOT_STICKY
            }
            ACTION_START, null -> startListening()
        }
        return START_STICKY
    }

    private fun startListening() {
        if (active) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            saveStatus("إذن الميكروفون غير متاح. افتح سحاب وامنح الإذن.")
            stopSelf()
            return
        }
        try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            active = true
            recognitionLifecycle.activate()
            saveListening(true)
            saveStatus("سحاب يستمع في الخلفية")
            startRecognition()
            interruptedTaskNotice?.let { notice ->
                handler.postDelayed({ if (active) saveStatus(notice) }, 1400L)
                interruptedTaskNotice = null
            }
        } catch (_: SecurityException) {
            saveStatus("منع Android تشغيل الميكروفون في الخلفية. افتح سحاب وابدأ الاستماع من جديد.")
            stopSelf()
        } catch (_: Exception) {
            saveStatus("تعذر تشغيل الاستماع المستمر على هذا الجهاز")
            stopSelf()
        }
    }

    private fun createPreferredRecognizer(): SpeechRecognizer? {
        val localOnly = getSharedPreferences(PREFS, MODE_PRIVATE)
            .getBoolean(KEY_LOCAL_ONLY, false)

        // Match the proven 0.3.0 (versionCode 5) path by default:
        // use Android's configured speech provider, which can select its best
        // available Arabic model. Do not force a separate on-device engine
        // merely because the device advertises one.
        if (!localOnly) {
            usingOnDeviceRecognizer = false
            return SpeechRecognizer.createSpeechRecognizer(this)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val available = try {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
            } catch (_: Exception) {
                false
            }
            if (available) {
                return try {
                    usingOnDeviceRecognizer = true
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
                } catch (_: Exception) {
                    usingOnDeviceRecognizer = false
                    null
                }
            }
        }
        usingOnDeviceRecognizer = false
        return null
    }

    private fun startRecognition() {
        if (!active || recognitionInProgress || !recognitionLifecycle.beginSession()) return
        try {
            // Match v5 by attempting the configured provider directly instead
            // of blocking startup on a separate availability probe.
            // The known-good v5 implementation created a fresh Android recognizer
            // for every listening cycle. Keep that provider lifecycle: some OEM
            // speech services leave a reused instance stuck after final results.
            resetRecognizer()
            usingOnDeviceRecognizer = false
            val speech = createPreferredRecognizer() ?: run {
                recognitionLifecycle.markBackoff()
                saveStatus("وضع محلي فقط مفعّل، لكن لا يوجد محرك تعرف صوتي محلي متاح. اسمح بمزود النظام أو ثبّت حزمة التعرف دون اتصال.")
                return
            }
            recognizer = speech
            val generation = ++recognizerGeneration
            speech.setRecognitionListener(object : RecognitionListener {
                    private fun isCurrentSession(): Boolean =
                        recognizer === speech && recognizerGeneration == generation
                    override fun onReadyForSpeech(params: Bundle?) {
                        if (!isCurrentSession()) return
                        recognitionLifecycle.markListening()
                        consecutiveRecognitionErrors = 0
                        muteRecognitionChimeWindow()
                        saveStatus(if (usingOnDeviceRecognizer) "سحاب يستمع محلياً على الجهاز..." else "سحاب يستمع عبر مزود الصوت المتاح...")
                    }
                    override fun onBeginningOfSpeech() {
                        if (!isCurrentSession()) return
                        recognitionLifecycle.markListening()
                        handler.removeCallbacks(recognitionWatchdog)
                        handler.postDelayed(recognitionWatchdog, 60000L)
                        saveStatus("أسمع أمرك...")
                    }
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() {
                        if (!isCurrentSession()) return
                        recognitionLifecycle.markFinalizing()
                        muteRecognitionChimeWindow()
                    }
                    override fun onError(error: Int) {
                        if (!isCurrentSession() || !active || recognitionResultHandled) return
                        recognitionInProgress = false
                        recognitionResultHandled = false
                        recognitionLifecycle.markBackoff()
                        handler.removeCallbacks(recognitionWatchdog)
                        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                            saveStatus("تعذر الاستماع: إذن الميكروفون غير متاح.")
                            stopListening()
                            return
                        }
                        consecutiveRecognitionErrors++
                        val reason = when (error) {
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "تعذر الاتصال بخدمة التعرف الصوتي؛ سأحاول مجدداً"
                            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "لم ألتقط كلاماً واضحاً؛ أعود للاستماع"
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "خدمة الصوت مشغولة؛ أنتظر ثم أعيد المحاولة"
                            SpeechRecognizer.ERROR_CLIENT -> "أعيد تهيئة محرك الاستماع..."
                            else -> "تعثر التعرف الصوتي (رمز $error)؛ سأحاول مجدداً"
                        }
                        saveStatus(reason)
                        if (error == SpeechRecognizer.ERROR_CLIENT) resetRecognizer()
                        val backoff = (500L * (1L shl (consecutiveRecognitionErrors - 1).coerceIn(0, 3))).coerceAtMost(4000L)
                        val delay = when (error) {
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> maxOf(1500L, backoff)
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> maxOf(1800L, backoff)
                            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 350L
                            else -> backoff
                        }
                        scheduleRecognitionRestart(delay)
                    }
                    override fun onResults(results: Bundle?) {
                        if (!isCurrentSession() || !active || recognitionResultHandled) return
                        recognitionResultHandled = true
                        recognitionInProgress = false
                        recognitionLifecycle.markCompleted()
                        handler.removeCallbacks(recognitionWatchdog)
                        consecutiveRecognitionErrors = 0
                        val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull().orEmpty()
                        lastPartialTranscript = ""
                        if (spoken.isNotBlank()) {
                            val dictationWasActive = dictationMode
                            val focusedFieldAvailable = !dictationWasActive ||
                                SahabAccessibilityService.hasFocusedTextField()
                            if (dictationWasActive && !focusedFieldAvailable) {
                                dictationMode = false
                                saveStatus("انتهى الإملاء لأن حقل الكتابة لم يعد نشطاً.")
                            }
                            val commandInput = if (dictationWasActive) {
                                DictationModePolicy.stripWakePrefix(spoken)
                            } else spoken
                            val interpretation = SahabIntentInterpreter.interpret(commandInput)
                            val executeDuringDictation = !dictationWasActive ||
                                DictationModePolicy.shouldExecute(
                                    spoken, interpretation.command, interpretation.taskPlan != null
                                )
                            if (dictationWasActive && !executeDuringDictation) {
                                val appended = focusedFieldAvailable &&
                                    SahabAccessibilityService.appendText(VoiceCommandParser.removeEmoji(spoken))
                                if (appended) {
                                    saveStatus("تمت إضافة الكلام إلى النص.")
                                } else {
                                    dictationMode = false
                                    saveStatus("انتهى الإملاء؛ لم أتعرف على حقل كتابة نشط.")
                                }
                            } else if (dictationWasActive && !focusedFieldAvailable &&
                                !DictationModePolicy.isAlwaysAllowed(interpretation.command)
                            ) {
                                saveStatus("انتهى الإملاء. لم أنفذ العبارة كأمر لأن حقل الكتابة لم يعد نشطاً.")
                            } else {
                                if (dictationWasActive &&
                                    !DictationModePolicy.isAlwaysAllowed(interpretation.command)
                                ) {
                                    dictationMode = false
                                }
                                saveStatus("استلمت أمراً صوتياً؛ أحلله الآن.")
                                val currentPackage = SahabAccessibilityService.currentPackage()
                                val priorContext = DialogueContextMemory.current(currentPackage)
                                if (!taskRunning ||
                                    interpretation.command == SahabCommand.StopListening ||
                                    interpretation.command == SahabCommand.CancelTask
                                ) {
                                    when {
                                        interpretation.command == SahabCommand.TapReference && priorContext == null ->
                                            saveStatus("لا يوجد مرجع حديث وواضح على الشاشة. اقرأ النتائج أو حدد عنصراً أولاً.")
                                        interpretation.taskPlan != null -> {
                                            DialogueContextMemory.record(
                                                interpretation, currentPackage,
                                                SahabAccessibilityService.currentScreenSignature()
                                            )
                                            executePlan(interpretation.taskPlan)
                                        }
                                        interpretation.requiresClarification ->
                                            saveStatus("لم أفهم الهدف المقصود. اذكر اسم التطبيق أو العنصر أو النص المطلوب.")
                                        else -> {
                                            DialogueContextMemory.record(
                                                interpretation, currentPackage,
                                                SahabAccessibilityService.currentScreenSignature()
                                            )
                                            executeCommand(interpretation.command, spoken)
                                        }
                                    }
                                }
                            }
                        } else {
                            saveStatus("لم تصلني نتيجة نهائية واضحة؛ أعود للاستماع...")
                        }
                        scheduleRecognitionRestart(350L)
                    }
                    override fun onPartialResults(partialResults: Bundle?) {
                        if (!isCurrentSession()) return
                        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull().orEmpty().trim()
                        if (partial.isNotBlank() && partial != lastPartialTranscript) {
                            lastPartialTranscript = partial
                            saveStatusQuietly("أستمع إلى أمرك...")
                        }
                    }
                    override fun onLanguageDetection(results: Bundle) {
                        if (!isCurrentSession()) return
                        if (Build.VERSION.SDK_INT >= 34) {
                            val tag = results.getString(SpeechRecognizer.DETECTED_LANGUAGE)
                            if (!tag.isNullOrBlank()) saveStatusQuietly("سحاب يستمع...")
                        }
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                // EXTRA_LANGUAGE is important: the v5 implementation explicitly
                // requested Arabic. LANGUAGE_PREFERENCE alone is only a hint.
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                // Match v5: leave provider-specific Arabic phrase segmentation at its default.
                // Ask the selected provider for offline recognition first.
                // When local-only is disabled, the provider may still fall back
                // according to its own configuration and network policy.
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            handler.removeCallbacks(restartRecognition)
            recognitionInProgress = true
            recognitionResultHandled = false
            lastPartialTranscript = ""
            handler.removeCallbacks(recognitionWatchdog)
            handler.postDelayed(recognitionWatchdog, 45000L)
            speech.startListening(request)
        } catch (_: SecurityException) {
            recognitionInProgress = false
            recognitionLifecycle.markBackoff()
            handler.removeCallbacks(recognitionWatchdog)
            saveStatus("فقد سحاب إذن استخدام الميكروفون")
            stopListening()
        } catch (_: Exception) {
            recognitionInProgress = false
            recognitionLifecycle.markBackoff()
            handler.removeCallbacks(recognitionWatchdog)
            consecutiveRecognitionErrors++
            scheduleRecognitionRestart((700L * consecutiveRecognitionErrors.coerceAtMost(5)).coerceAtMost(3500L))
        }
    }

    private fun scheduleRecognitionRestart(delayMs: Long) {
        if (!active) return
        recognitionLifecycle.markBackoff()
        handler.removeCallbacks(restartRecognition)
        handler.postDelayed(restartRecognition, delayMs)
    }

    private fun resetRecognizer() {
        recognizerGeneration++
        val old = recognizer
        recognizer = null
        usingOnDeviceRecognizer = false
        recognitionInProgress = false
        recognitionResultHandled = true
        try {
            old?.cancel()
        } catch (_: Exception) {
            // Ignore a recognizer that has already stopped.
        }
        try {
            old?.destroy()
        } catch (_: Exception) {
            // Ignore teardown errors and recreate on the next cycle.
        }
    }

    private fun speakResults(text: String, styleContext: String = text) {
        if (text.isBlank() || !active) return
        recognitionResultHandled = true
        recognitionInProgress = false
        recognitionLifecycle.markSpeaking()
        handler.removeCallbacks(recognitionWatchdog)
        resetRecognizer()
        var resumed = false
        fun resumeListening() {
            if (resumed) return
            resumed = true
            speechResumeCallback = null
            abandonSpeechAudioFocus()
            recognitionResultHandled = false
            handler.post {
                if (active) {
                    recognitionLifecycle.resumeAfterSpeech()
                    startRecognition()
                }
            }
        }
        speechResumeCallback = ::resumeListening
        // Respect the phone's quiet state and the user's media-volume threshold.
        // Commands still execute; only spoken feedback is suppressed.
        if (!isVoiceOutputAllowed()) {
            resumeListening()
            return
        }
        if (!requestSpeechAudioFocus()) {
            saveStatus("لم أحصل على أولوية الصوت للنطق؛ أتابع الاستماع دون مقاطعة الصوت الآخر.")
            resumeListening()
            return
        }
        if (resultSpeaker == null) {
            resultSpeaker = TextToSpeech(applicationContext) { status ->
                if (resumed) return@TextToSpeech
                if (status == TextToSpeech.SUCCESS) {
                    resultSpeaker?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) = resumeListening()
                        override fun onError(utteranceId: String?) = resumeListening()
                        override fun onStop(utteranceId: String?, interrupted: Boolean) = resumeListening()
                    })
                    val language = resultSpeaker?.setLanguage(SpeechLanguagePolicy.localeFor(text, resultSpeaker))
                    if (language != TextToSpeech.LANG_MISSING_DATA &&
                        language != TextToSpeech.LANG_NOT_SUPPORTED) {
                        applyAutomaticVoiceStyle(styleContext)
                        val result = resultSpeaker?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "SAHAB_READ_RESULTS")
                        if (result == TextToSpeech.ERROR) resumeListening()
                    } else {
                        saveStatus("لا توجد بيانات صوت عربية جاهزة. افتح إعدادات تحويل النص إلى كلام في Android، واختر محركاً مثل Speech Services by Google، ثم نزّل بيانات الصوت العربي.")
                        resumeListening()
                    }
                } else {
                    saveStatus("تعذر تشغيل محرك النطق؛ عرضت النتائج على الشاشة.")
                    resumeListening()
                }
            }
            return
        }
        val language = resultSpeaker?.setLanguage(SpeechLanguagePolicy.localeFor(text, resultSpeaker))
        if (language != TextToSpeech.LANG_MISSING_DATA &&
            language != TextToSpeech.LANG_NOT_SUPPORTED) {
            applyAutomaticVoiceStyle(styleContext)
            val result = resultSpeaker?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "SAHAB_READ_RESULTS")
            if (result == TextToSpeech.ERROR) resumeListening()
        } else {
            saveStatus("لا توجد بيانات صوت عربية جاهزة. افتح إعدادات تحويل النص إلى كلام في Android، واختر محركاً مثل Speech Services by Google، ثم نزّل بيانات الصوت العربي.")
            resumeListening()
        }
    }

    private fun requestSpeechAudioFocus(): Boolean {
        return try {
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(speechAudioFocusListener, handler)
                .setWillPauseWhenDucked(false)
                .build()
            if (audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                speechAudioFocusRequest = request
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun abandonSpeechAudioFocus() {
        val request = speechAudioFocusRequest ?: return
        speechAudioFocusRequest = null
        try {
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager
            audio.abandonAudioFocusRequest(request)
        } catch (_: Exception) {
            // Focus may already have been released by the system.
        }
    }

    private fun isVoiceOutputAllowed(): Boolean {
        return try {
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager
            if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return false
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            max > 0 && current.toFloat() / max >= 0.2f
        } catch (_: Exception) {
            false
        }
    }

    private fun applyAutomaticVoiceStyle(contextText: String) {
        val style = VoicePersonaPolicy.styleFor(contextText)
        resultSpeaker?.setPitch(style.pitch)
        resultSpeaker?.setSpeechRate(style.speechRate)
    }

    private fun saveStatusQuietly(@Suppress("UNUSED_PARAMETER") value: String) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString(KEY_STATUS, "سحاب يستمع للأوامر الصوتية").apply()
    }

    private fun executePlan(plan: SahabTaskPlan) {
        if (taskRunning || !taskState.start(plan.actions.size)) return
        taskRunning = true
        val generation = ++taskGeneration
        TaskCheckpointStore.begin(this, plan.actions.size, SahabAccessibilityService.currentPackage())
        val learningSkillId = SkillMemory.skillId(plan.actions)
        val now = System.currentTimeMillis()
        val priorOutcome = SkillMemory.outcomes(this).firstOrNull { it.skillId == learningSkillId }
            ?.takeIf { SkillLearningPolicy.isEvidenceFresh(it.updatedAt, now) }
        val adaptiveRetryBudget = SkillLearningPolicy.retryBudget(
            priorOutcome?.successes ?: 0,
            priorOutcome?.failures ?: 0
        )
        SahabDiagnostics.record(this, "TASK_STARTED")
        var lastTypedText = ""
        var fieldAttempts = 0
        val guardedActionSteps = mutableSetOf<Int>()
        saveStatus("فهمت المهمة. أنفذ خطواتها الآن.")

        fun finish(message: String, succeeded: Boolean? = null) {
            if (!taskRunning || generation != taskGeneration) return
            taskRunning = false
            taskState.complete()
            TaskCheckpointStore.clear(this)
            // Only explicit verified outcomes train a skill. Cancellation,
            // ambiguity, missing permissions and unattempted steps are unknown,
            // not evidence that the underlying skill itself failed.
            if (succeeded != null) {
                SkillMemory.recordOutcome(this, learningSkillId, succeeded)
            }
            SahabDiagnostics.record(this, "TASK_FINISHED", succeeded)
            saveStatus(message)
        }

        fun runStep(index: Int) {
            taskState.resumed()
            if (!active || !taskRunning || generation != taskGeneration) {
                taskState.cancel()
                finish("توقفت المهمة لأن الاستماع لم يعد نشطاً.")
                return
            }
            val modalState = SahabAccessibilityService.currentModalState()
            if (modalState.blocksAutomation) {
                finish(modalState.userMessage)
                return
            }
            if (index >= plan.actions.size) {
                finish("انتهيت من تنفيذ خطوات المهمة.", true)
                return
            }
            val action = plan.actions[index]
            if (action !is SahabTaskAction.SendMessage && guardedActionSteps.add(index)) {
                val packageName = SahabAccessibilityService.currentPackage().orEmpty()
                val actionKey = when (action) {
                    SahabTaskAction.OpenChatGPT -> "TASK_OPEN_CHATGPT"
                    is SahabTaskAction.OpenInstalledApp -> "TASK_OPEN_APP|$packageName|${action.spokenName}"
                    is SahabTaskAction.SearchInApp -> "TASK_SEARCH_APP|$packageName|${action.spokenName}|${action.query}"
                    is SahabTaskAction.SearchCurrentApp -> "TASK_SEARCH_CURRENT|$packageName|${action.query}"
                    is SahabTaskAction.OpenUrl -> "TASK_OPEN_URL|$packageName|${action.url}"
                    is SahabTaskAction.TypeText -> "TASK_TYPE_TEXT|$packageName|${action.chatComposerOnly}|${action.text}"
                    SahabTaskAction.SendMessage -> "TASK_SEND"
                }
                if (!RecentActionGuard.allow(actionKey)) {
                    SahabDiagnostics.record(this, "TASK_DUPLICATE_ACTION_BLOCKED")
                    finish("تجاهلت تكرار خطوة من المهمة خلال لحظات قليلة لحماية التطبيق المفتوح.")
                    return
                }
            }
            taskState.checkpoint(index + 1)
            TaskCheckpointStore.update(this, index + 1, plan.actions.size, SahabAccessibilityService.currentPackage())
            when (action) {
                SahabTaskAction.OpenChatGPT -> {
                    val matches = AppCatalog.findMatches(this, "شات جي بي تي")
                    val installed = matches.singleOrNull()
                    val opened = if (installed == null) null else AppCatalog.launch(this, "شات جي بي تي")
                    if (installed == null && matches.size > 1) {
                        finish("وجدت أكثر من نسخة من ChatGPT. اختر النسخة المطلوبة من زر التطبيقات المثبتة ثم أعد الأمر.")
                    } else if (opened != null) {
                        saveStatus("أرسلت طلب فتح ChatGPT. أتحقق من ظهوره...")
                        handler.postDelayed({
                            if (!taskRunning || generation != taskGeneration) return@postDelayed
                            if (SahabAccessibilityService.isPackageForeground(opened.packageName)) {
                                SahabDiagnostics.record(this, "CHATGPT_LAUNCH", true)
                                saveStatus("ظهر تطبيق ChatGPT. أنتظر خانة الرسالة...")
                                runStep(index + 1)
                            } else {
                                SahabDiagnostics.record(this, "CHATGPT_LAUNCH", false)
                                finish("تم العثور على ChatGPT، لكن لم أتحقق من ظهوره في المقدمة. لم أكتب أو أرسل شيئاً.")
                            }
                        }, 1300L)
                    } else {
                        finish("لم أجد تطبيق ChatGPT مثبتاً أو تعذر تشغيله. لم أفتح المتصفح تلقائياً.")
                    }
                }
                is SahabTaskAction.OpenInstalledApp -> {
                    val matches = AppCatalog.findMatches(this, action.spokenName)
                    val installed = matches.singleOrNull()
                    if (installed == null && matches.size > 1) {
                        finish("وجدت أكثر من تطبيق مطابق: ${matches.take(5).joinToString("، ") { it.label }}. استخدم زر التطبيقات المثبتة واختر التطبيق المقصود.")
                    } else if (installed == null) {
                        finish("لم أجد تطبيقاً مثبتاً باسم ${action.spokenName}. لم أفتح المتصفح.")
                    } else {
                        val opened = AppCatalog.launch(this, action.spokenName)
                        if (opened == null) finish("وجدت ${installed.label} لكنه لم يفتح. لم أفتح المتصفح.")
                        else handler.postDelayed({
                            val verified = SahabAccessibilityService.isPackageForeground(installed.packageName)
                            SahabDiagnostics.record(this, "APP_LAUNCH", verified)
                            finish(if (verified) "فتحت تطبيق ${installed.label} وتأكدت من ظهوره."
                                else "أرسلت طلب فتح ${installed.label}، لكن لم أتحقق من ظهوره في المقدمة.", verified)
                        }, 1100L)
                    }
                }
                is SahabTaskAction.SearchCurrentApp -> {
                    SahabDiagnostics.record(this, "CURRENT_APP_SEARCH")
                    searchCurrentApp(action.query, generation, adaptiveRetryBudget) { message, verified -> finish(message, verified) }
                }
                is SahabTaskAction.SearchInApp -> {
                    val matches = AppCatalog.findMatches(this, action.spokenName)
                    val installed = matches.singleOrNull()
                    val opened = if (installed == null) null else AppCatalog.launch(this, action.spokenName)
                    if (installed == null && matches.size > 1) {
                        finish("وجدت أكثر من تطبيق مطابق: ${matches.take(5).joinToString("، ") { it.label }}. اختر التطبيق من زر التطبيقات المثبتة ثم أعد أمر البحث.")
                    } else if (installed == null) {
                        finish("تطبيق ${action.spokenName} غير مثبت. لم أستخدم المتصفح.")
                    } else if (opened == null) {
                        finish("وجدت ${installed.label} لكنه تعذر تشغيله. لم أستخدم المتصفح.")
                    } else {
                        saveStatus("أرسلت طلب فتح ${opened.label}. أتحقق من ظهور التطبيق...")
                        fun retrySearch(attempt: Int) {
                            if (!taskRunning || generation != taskGeneration) return
                            val modalState = SahabAccessibilityService.currentModalState()
                            if (modalState.blocksAutomation) {
                                finish(modalState.userMessage)
                                return
                            }
                            if (attempt >= 5) {
                                finish("فتحت ${opened.label} لكن لم أتعرف على واجهة البحث. لم أفتح المتصفح.")
                                return
                            }
                            if (!SahabAccessibilityService.isPackageForeground(installed.packageName)) {
                                if (taskState.retry(adaptiveRetryBudget)) {
                                    taskState.waiting()
                                    saveStatus("أنتظر ظهور ${opened.label} في المقدمة قبل التفاعل معه...")
                                    handler.postDelayed({ retrySearch(attempt + 1) }, 650L)
                                } else {
                                    finish("لم أتحقق من ظهور ${opened.label} في المقدمة؛ أوقفت البحث لحماية التطبيق المفتوح.")
                                }
                                return
                            }
                            fun typeAndSubmit(alreadyTyped: Boolean = false) {
                                if (!taskRunning || generation != taskGeneration) return
                                val typed = alreadyTyped || SahabAccessibilityService.typeSearchText(action.query)
                                if (!typed) {
                                    if (!taskState.retry(adaptiveRetryBudget)) {
                                        finish("بلغت المهمة حد إعادة المحاولة الآمن.")
                                        return
                                    }
                                    taskState.waiting()
                                    handler.postDelayed({ retrySearch(attempt + 1) }, 500L)
                                    return
                                }
                                saveStatus("كتبت عبارة البحث داخل ${opened.label}. أبحث عن زر تنفيذ البحث...")
                                handler.postDelayed({
                                    if (!taskRunning || generation != taskGeneration) return@postDelayed
                                    val submitted = SahabAccessibilityService.submitSearch()
                                    SahabDiagnostics.record(this, "IN_APP_SEARCH", submitted)
                                    val visibleResults = if (submitted) SahabAccessibilityService.readInteractiveResults() else emptyList()
                                    val verified = submitted && visibleResults.isNotEmpty()
                                    finish(
                                        when {
                                            !submitted -> "كتبت عبارة البحث داخل ${opened.label}، لكن لم أجد زر تنفيذ البحث. راجع الحقل واضغط بحث."
                                            verified -> "نفذت البحث داخل ${opened.label} وتعرفت على ${visibleResults.size} نتيجة ظاهرة."
                                            else -> "أرسلت البحث داخل ${opened.label}، لكن لم أتحقق من ظهور نتائج قابلة للقراءة."
                                        },
                                        verified
                                    )
                                }, 450L)
                            }
                            val searchOpened = SahabAccessibilityService.clickAnyScreenElement(
                                AppInteractionProfiles.searchLabels(installed.packageName)
                            )
                            if (searchOpened) {
                                handler.postDelayed({ typeAndSubmit() }, 650L)
                            } else if (SahabAccessibilityService.typeSearchText(action.query)) {
                                typeAndSubmit(true)
                            } else if (taskState.retry(adaptiveRetryBudget)) {
                                taskState.waiting()
                                handler.postDelayed({ retrySearch(attempt + 1) }, 650L)
                            } else {
                                finish("بلغت المهمة حد إعادة المحاولة الآمن.")
                            }
                        }
                        handler.postDelayed({
                            if (!taskRunning || generation != taskGeneration) return@postDelayed
                            if (SahabAccessibilityService.isPackageForeground(installed.packageName)) retrySearch(0)
                            else finish("لم أتحقق من ظهور ${installed.label} في المقدمة؛ أوقفت البحث ولم أفتح المتصفح.")
                        }, 1200L)
                    }
                }
                is SahabTaskAction.OpenUrl -> {
                    if (openWebUrl(action.url)) handler.postDelayed({
                        val verified = SahabAccessibilityService.hasExternalWindow()
                        finish(if (verified) "فتحت ${action.label} وظهرت شاشة خارج سحاب." else "أرسلت طلب فتح ${action.label} لكن لم أتحقق من ظهور الصفحة.", verified)
                    }, 1300L) else finish("تعذر فتح ${action.label}. تأكد من وجود متصفح.")
                }
                is SahabTaskAction.TypeText -> {
                    val typed = if (action.chatComposerOnly) {
                        SahabAccessibilityService.typeIntoMessageField(action.text)
                    } else {
                        SahabAccessibilityService.typeText(action.text)
                    }
                    if (!typed && fieldAttempts < 4) {
                        fieldAttempts++
                        if (!taskState.retry(adaptiveRetryBudget)) {
                            finish("بلغت المهمة حد إعادة المحاولة الآمن.")
                            return
                        }
                        saveStatus("أنتظر ظهور خانة الرسالة وأحاول تحديدها...")
                        taskState.waiting()
                handler.postDelayed({ runStep(index) }, 700L)
                    } else if (!typed) {
                        finish("لم أتعرف بأمان على خانة الرسالة بعد عدة محاولات. لم أكتب أو أرسل شيئاً.")
                    } else {
                        fieldAttempts = 0
                        lastTypedText = action.text
                        saveStatus("كتبت النص. أتحقق من ظهوره في الحقل...")
                        handler.postDelayed({
                            if (!taskRunning || generation != taskGeneration) return@postDelayed
                            val actualText = SahabAccessibilityService.readFocusedFieldText().orEmpty().trim()
                            val expectedText = action.text.trim()
                            val verified = actualText.isNotBlank() &&
                                (actualText.contains(expectedText) || expectedText.contains(actualText))
                            if (verified) {
                                saveStatus("تأكدت من ظهور النص. أنتقل إلى الخطوة التالية...")
                                runStep(index + 1)
                            } else {
                                finish("لم أتحقق من ظهور النص في حقل الكتابة. لن أرسل شيئاً.", false)
                            }
                        }, 300L)
                    }
                }
                SahabTaskAction.SendMessage -> {
                    // Sending is irreversible from SAHAB's point of view.
                    // Never retry it automatically or replay the same payload
                    // across recognizer sessions during the duplicate window.
                    val sendKey = "SEND|${SahabAccessibilityService.currentPackage().orEmpty()}|$lastTypedText"
                    if (!RecentActionGuard.allow(sendKey)) {
                        finish("تجاهلت محاولة إرسال مكررة خلال ثوانٍ قليلة لحماية المحادثة.")
                        return
                    }
                    val beforeSignature = SahabAccessibilityService.currentScreenSignature()
                    val sendAccepted = SahabAccessibilityService.sendMessage()
                    if (!sendAccepted) {
                        finish("لم أتحقق من تنفيذ الإرسال؛ أبقيت المهمة متوقفة لتجنب إرسال مكرر.")
                    } else {
                        saveStatus("أرسلت طلب الإرسال مرة واحدة. أتحقق من ظهور الرسالة...")
                        handler.postDelayed({
                            if (!taskRunning || generation != taskGeneration) return@postDelayed
                            val afterSignature = SahabAccessibilityService.currentScreenSignature()
                            val signatureChanged = afterSignature != null && afterSignature != beforeSignature
                            val textAppeared = lastTypedText.isNotBlank() &&
                                SahabAccessibilityService.screenContainsText(lastTypedText)
                            val verified = signatureChanged && textAppeared
                            finish(
                                if (verified) "تم إرسال السؤال وظهر نصه في المحادثة."
                                else "أُرسل طلب الإرسال مرة واحدة، لكن لم أتحقق من ظهور الرسالة. راجع المحادثة يدوياً.",
                                if (verified) true else null
                            )
                        }, 900L)
                    }
                }
            }
        }
        runStep(0)
    }

    private fun searchCurrentApp(
        query: String,
        generation: Long,
        retryBudget: Int,
        completion: (String, Boolean) -> Unit
    ) {
        fun attempt(number: Int) {
            if (!taskRunning || generation != taskGeneration) return
            val modalState = SahabAccessibilityService.currentModalState()
            if (modalState.blocksAutomation) {
                completion(modalState.userMessage, false)
                return
            }
            if (number >= 5) {
                completion("لم أتعرف على زر البحث في التطبيق الحالي. لم أفتح المتصفح.", false)
                return
            }
            fun typeAndSubmit(alreadyTyped: Boolean = false) {
                if (!taskRunning || generation != taskGeneration) return
                val typed = alreadyTyped || SahabAccessibilityService.typeSearchText(query)
                if (!typed) {
                    if (!taskState.retry(retryBudget)) {
                        completion("بلغ البحث حد إعادة المحاولة الآمن.", false)
                        return
                    }
                    taskState.waiting()
                    handler.postDelayed({ attempt(number + 1) }, 500L)
                    return
                }
                handler.postDelayed({
                    if (!taskRunning || generation != taskGeneration) return@postDelayed
                    val submitted = SahabAccessibilityService.submitSearch()
                    SahabDiagnostics.record(this, "CURRENT_APP_SEARCH", submitted)
                    val visibleResults = if (submitted) SahabAccessibilityService.readInteractiveResults() else emptyList()
                    val verified = submitted && visibleResults.isNotEmpty()
                    completion(
                        when {
                            !submitted -> "كتبت عبارة البحث، لكن تعذر تنفيذ البحث تلقائياً."
                            verified -> "نفذت البحث داخل التطبيق الحالي وتعرفت على ${visibleResults.size} نتيجة ظاهرة."
                            else -> "أرسلت البحث، لكن لم أتحقق من ظهور نتائج قابلة للقراءة."
                        },
                        verified
                    )
                }, 450L)
            }
            val currentPackage = SahabAccessibilityService.currentPackage().orEmpty()
            val opened = SahabAccessibilityService.clickAnyScreenElement(
                AppInteractionProfiles.searchLabels(currentPackage)
            )
            if (opened) handler.postDelayed({ typeAndSubmit() }, 550L)
            else if (SahabAccessibilityService.typeSearchText(query)) typeAndSubmit(true)
            else if (taskState.retry(retryBudget)) {
                taskState.waiting()
                handler.postDelayed({ attempt(number + 1) }, 600L)
            } else completion("بلغ البحث حد إعادة المحاولة الآمن.", false)
        }
        attempt(0)
    }

    private fun openWebUrl(url: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            SahabAccessibilityService.launchIntent(intent)
        } catch (_: Exception) {
            false
        }
    }

    private fun muteRecognitionChimeWindow() {
        // SpeechRecognizer has no public "mute its own chime" API. Avoid
        // muting notifications for the whole listening session: mute only
        // briefly around recognizer start/end and restore the user's levels.
        handler.removeCallbacks(restoreRecognitionBeeps)
        silenceRecognitionBeeps()
        handler.postDelayed(restoreRecognitionBeeps, 500L)
    }

    private fun silenceRecognitionBeeps() {
        try {
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager
            if (previousSystemMuted == null) {
                previousSystemVolume = audio.getStreamVolume(AudioManager.STREAM_SYSTEM)
                previousSystemMuted = audio.isStreamMute(AudioManager.STREAM_SYSTEM)
            }
            if (previousNotificationMuted == null) {
                previousNotificationVolume = audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
                previousNotificationMuted = audio.isStreamMute(AudioManager.STREAM_NOTIFICATION)
            }
            if (previousSystemMuted == false) {
                audio.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0)
            }
            if (previousNotificationMuted == false) {
                audio.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_MUTE, 0)
            }
        } catch (_: Exception) {
            // Some device policies do not allow muting every system audio stream.
        }
    }

    private fun restoreSystemVolume() {
        try {
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager
            if (previousSystemMuted == false && audio.isStreamMute(AudioManager.STREAM_SYSTEM)) {
                audio.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0)
            }
            if (previousNotificationMuted == false && audio.isStreamMute(AudioManager.STREAM_NOTIFICATION)) {
                audio.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_UNMUTE, 0)
            }
        } catch (_: Exception) {
            // Keep shutdown safe if the device blocks volume restoration.
        } finally {
            previousSystemVolume = null
            previousNotificationVolume = null
            previousSystemMuted = null
            previousNotificationMuted = null
        }
    }

    private fun executeCommand(command: SahabCommand, spoken: String) {
        if (dictationMode &&
            command !is SahabCommand.StartDictation &&
            command !is SahabCommand.StopDictation &&
            command != SahabCommand.StopListening &&
            !SahabAccessibilityService.hasFocusedTextField()
        ) {
            dictationMode = false
            saveStatus("انتهى الإملاء لأن حقل الكتابة لم يعد نشطاً.")
        }
        when (command) {
            is SahabCommand.Scroll -> {
                saveStatus("أنفذ التمرير وأتحقق من تحرك الشاشة...")
                SahabAccessibilityService.scrollCurrentScreenVerified(
                    command.direction, command.steps, command.fraction
                ) { accepted, changed ->
                    SahabDiagnostics.record(this, "SCROLL", accepted && changed)
                    saveStatus(when {
                        !accepted -> "تعذر بدء التمرير. تحقق من خدمة إمكانية الوصول."
                        changed -> "تم التمرير وتغير محتوى الشاشة."
                        else -> "أرسلت إيماءة التمرير، لكن لم أتحقق من تغير الشاشة. لم أكررها تلقائياً."
                    })
                }
            }
            is SahabCommand.Brightness -> setBrightness(command.percent)
            is SahabCommand.BrightnessAdjust -> adjustBrightness(command.delta)
            SahabCommand.BrightnessUp -> adjustBrightness(1)
            SahabCommand.BrightnessDown -> adjustBrightness(-1)
            SahabCommand.TapReference -> {
                saveStatus("أتحقق من مرجعك إلى آخر عنصر على الشاشة الحالية...")
                SahabAccessibilityService.clickLastVerifiedTarget { accepted, changed ->
                    SahabDiagnostics.record(this, "REFERENCE_TAP", accepted && changed)
                    saveStatus(when {
                        !accepted -> "لم أجد مرجعاً واضحاً وصالحاً على الشاشة الحالية. قل اسم العنصر أو اقرأ النتائج مجدداً."
                        changed -> "نفذت الإجراء على العنصر الذي أشرت إليه وتغيرت الشاشة."
                        else -> "أرسلت الضغط على العنصر المشار إليه، لكن لم أتحقق من تغير الشاشة. لن أكرره تلقائياً."
                    })
                }
            }
            is SahabCommand.Tap -> {
                saveStatus("أبحث عن العنصر المطلوب وأتحقق من نتيجة الضغط...")
                SahabAccessibilityService.clickScreenElementVerified(command.target) { accepted, changed ->
                    SahabDiagnostics.record(this, "ELEMENT_TAP", accepted && changed)
                    saveStatus(when {
                        !accepted -> "لم أجد عنصراً واضحاً قابلاً للضغط."
                        changed -> "ضغطت على العنصر وتغيرت الشاشة."
                        else -> "أرسلت الضغط، لكن لم أتحقق من تغير الشاشة. لن أكرر الإجراء تلقائياً."
                    })
                }
            }
            is SahabCommand.TapOrdinal -> {
                saveStatus("أتحقق من العناصر المرئية قبل اختيار العنصر رقم ${command.index + 1}...")
                SahabAccessibilityService.clickScreenOrdinalVerified(command.index) { accepted, changed ->
                    SahabDiagnostics.record(this, "ORDINAL_TAP", accepted && changed)
                    saveStatus(when {
                        !accepted -> "لم أجد نتيجة مناسبة للترتيب المطلوب؛ لم أنفذ ضغطاً عشوائياً."
                        changed -> "تغيرت الشاشة بعد اختيار العنصر رقم ${command.index + 1}."
                        else -> "أرسلت الضغط على العنصر رقم ${command.index + 1}، لكن لم أستطع تأكيد تغير الشاشة. لن أكرر الضغط تلقائياً."
                    })
                }
            }
            is SahabCommand.LongPress -> {
                SahabAccessibilityService.longPressScreenElementVerified(command.target) { accepted, changed ->
                    SahabDiagnostics.record(this, "LONG_PRESS", accepted && changed)
                    saveStatus(when {
                        !accepted -> "لم أجد العنصر المطلوب للضغط المطول."
                        changed -> "نفذت الضغط المطول وتغيرت الشاشة."
                        else -> "أرسلت الضغط المطول، لكن لم أتحقق من تغير الشاشة. لن أكرره تلقائياً."
                    })
                }
            }
            is SahabCommand.Drag -> {
                SahabAccessibilityService.dragScreenElementsVerified(command.source, command.destination) { accepted, changed ->
                    SahabDiagnostics.record(this, "DRAG", accepted && changed)
                    saveStatus(when {
                        !accepted -> "لم أتعرف على موضعي العنصرين للسحب."
                        changed -> "نفذت السحب وتغيرت الشاشة."
                        else -> "أرسلت السحب، لكن لم أتحقق من تغير الشاشة. لن أكرره تلقائياً."
                    })
                }
            }
            SahabCommand.DismissKeyboard -> {
                val ok = SahabAccessibilityService.dismissKeyboard()
                SahabDiagnostics.record(this, "KEYBOARD_DISMISS", ok)
                saveStatus(if (ok) "أغلقت لوحة المفاتيح." else "لا يوجد حقل نشط يمكن إغلاق لوحة مفاتيحه.")
            }
            SahabCommand.CopySelection -> {
                val ok = SahabAccessibilityService.copyFocusedText()
                SahabDiagnostics.record(this, "COPY_TEXT", ok)
                saveStatus(if (ok) "نسخت النص المحدد إلى الحافظة." else "لم أجد تحديداً نصياً قابلاً للنسخ. حدد النص أولاً ثم قل: انسخ.")
            }
            SahabCommand.PasteIntoField -> {
                val ok = SahabAccessibilityService.pasteIntoFocusedField()
                SahabDiagnostics.record(this, "PASTE_TEXT", ok)
                saveStatus(if (ok) "لصقت محتوى الحافظة في الحقل النشط." else "افتح حقل كتابة نشطاً وحاول اللصق.")
            }
            SahabCommand.SelectAllText -> {
                val ok = SahabAccessibilityService.selectAllInFocusedField()
                SahabDiagnostics.record(this, "SELECT_ALL", ok)
                saveStatus(if (ok) "حددت النص داخل الحقل النشط." else "لم أجد نصاً في حقل كتابة نشط.")
            }
            is SahabCommand.SelectTextRange -> {
                val ok = SahabAccessibilityService.selectTextRange(command.startText, command.endText)
                SahabDiagnostics.record(this, "SELECT_TEXT_RANGE", ok)
                saveStatus(if (ok) "حددت المقطع المطلوب." else "لم أجد الكلمتين المحددتين داخل حقل الكتابة النشط.")
            }
            SahabCommand.DeletePreviousWord -> {
                val ok = SahabAccessibilityService.deletePreviousWord()
                SahabDiagnostics.record(this, "DELETE_PREVIOUS_WORD", ok)
                saveStatus(if (ok) "حذفت الكلمة السابقة من الحقل النشط." else "لم أتمكن من تحديد الكلمة السابقة في الحقل النشط.")
            }
            SahabCommand.DeleteSelection -> {
                val ok = SahabAccessibilityService.deleteSelection()
                SahabDiagnostics.record(this, "DELETE_SELECTION", ok)
                saveStatus(if (ok) "حذفت النص المحدد." else "لا يوجد تحديد نصي صالح للحذف.")
            }
            SahabCommand.DeleteAllText -> {
                val ok = SahabAccessibilityService.deleteAllText()
                SahabDiagnostics.record(this, "DELETE_ALL_TEXT", ok)
                saveStatus(if (ok) "أفرغت حقل الكتابة." else "لم أجد نصاً في حقل كتابة نشط.")
            }
            SahabCommand.InsertNewLine -> {
                val ok = SahabAccessibilityService.insertNewLine()
                SahabDiagnostics.record(this, "INSERT_NEW_LINE", ok)
                saveStatus(if (ok) "أضفت سطراً جديداً." else "الحقل الحالي لا يدعم إدراج سطر جديد أو لا يوجد حقل نشط.")
            }
            is SahabCommand.ReplaceText -> {
                val ok = SahabAccessibilityService.replaceText(command.oldText, command.newText)
                SahabDiagnostics.record(this, "REPLACE_TEXT", ok)
                saveStatus(if (ok) "استبدلت النص المطلوب بعد العثور على تطابق واحد." else "لم أجد تطابقاً واحداً واضحاً للنص المطلوب استبداله؛ لم أغيّر الحقل.")
            }
            SahabCommand.UndoTextEdit -> {
                val ok = SahabAccessibilityService.undoTextEdit()
                SahabDiagnostics.record(this, "UNDO_TEXT_EDIT", ok)
                saveStatus(if (ok) "تراجعت عن آخر تعديل نفذه سحاب." else "لا يوجد تعديل حديث يمكن التراجع عنه بأمان.")
            }
            is SahabCommand.TypeText -> {
                val ok = if (dictationMode) {
                    SahabAccessibilityService.appendText(command.text)
                } else {
                    SahabAccessibilityService.typeText(command.text)
                }
                saveStatus(if (ok) "أدخلت النص في الحقل النشط" else "افتح حقل الكتابة واضغط عليه أولاً")
            }
            SahabCommand.SendMessage -> {
                val sendKey = "SEND|${SahabAccessibilityService.currentPackage().orEmpty()}"
                if (!RecentActionGuard.allow(sendKey, windowMillis = 1800L)) {
                    saveStatus("تجاهلت تكرار أمر الإرسال خلال لحظات قليلة.")
                    return
                }
                val ok = SahabAccessibilityService.sendMessage()
                SahabDiagnostics.record(this, "EXPLICIT_SEND", ok)
                saveStatus(if (ok) "ضغطت زر الإرسال بناءً على طلبك." else "لم أجد زر إرسال.")
            }
            is SahabCommand.MediaControl -> {
                val ok = SahabAccessibilityService.controlMedia(command.action)
                val label = when (command.action) {
                    SahabCommand.MediaAction.PLAY -> "استئناف التشغيل"
                    SahabCommand.MediaAction.PAUSE -> "إيقاف التشغيل مؤقتاً"
                    SahabCommand.MediaAction.MUTE -> "كتم الصوت"
                    SahabCommand.MediaAction.UNMUTE -> "إلغاء كتم الصوت"
                }
                saveStatus(if (ok) "نفذت: $label" else "لم أجد زر التحكم المناسب في التطبيق الحالي.")
            }
            SahabCommand.ReadScreen -> {
                SahabDiagnostics.record(this, "SCREEN_READ_REQUESTED")
                saveStatus("ألتقط الشاشة وأحلل النصوص العربية محلياً...")
                SahabAccessibilityService.readScreenWithOcr { result ->
                    saveStatus("اكتمل تحليل الشاشة محلياً. أقرأ النص المتاح الآن.")
                    speakResults(result)
                }
            }
            SahabCommand.ReadResults -> {
                val results = SahabAccessibilityService.readInteractiveResults()
                SahabDiagnostics.record(this, "READ_RESULTS", results.isNotEmpty())
                if (results.isEmpty()) {
                    saveStatus("لم أتعرف على نتائج تفاعلية واضحة في الشاشة الحالية.")
                } else {
                    val spokenResults = results.mapIndexed { index, label -> "${index + 1}: $label" }
                        .joinToString("؛ ")
                    saveStatus("تعرفت على العناصر الظاهرة. أقرأها بالترتيب.")
                    speakResults("النتائج الظاهرة: $spokenResults")
                }
            }
            SahabCommand.StartQuestionCapture -> {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putBoolean(KEY_QUESTION_CAPTURE_MODE, true).apply()
                val launch = Intent(this, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_CAPTURE_QUESTION_PAGE
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                val opened = SahabAccessibilityService.launchIntent(launch)
                if (opened) {
                    saveStatus("وضع تصوير الأسئلة نشط. التقط الصفحة، وسأرسل النص إلى ChatGPT. قل السؤال التالي لتصوير صفحة أخرى، أو إنهاء وضع الأسئلة للخروج.")
                } else {
                    try {
                        startActivity(launch)
                        saveStatus("وضع تصوير الأسئلة نشط. التقط الصفحة، وسأرسل النص إلى ChatGPT.")
                    } catch (_: Exception) {
                        saveStatus("تعذر فتح الكاميرا من الخلفية. افتح سحاب ثم أعد الأمر.")
                    }
                }
            }
            SahabCommand.ImportQuestionImage -> {
                val launch = Intent(this, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_PICK_QUESTION_IMAGE
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                val opened = SahabAccessibilityService.launchIntent(launch)
                if (opened) saveStatus("اختر الصورة التي التقطتها؛ سأستخرج النص محلياً ثم أرسله إلى ChatGPT.")
                else try {
                    startActivity(launch)
                    saveStatus("اختر الصورة التي التقطتها؛ سأستخرج النص محلياً ثم أرسله إلى ChatGPT.")
                } catch (_: Exception) {
                    saveStatus("تعذر فتح اختيار الصور. افتح سحاب وقل: انسخ النص.")
                }
            }
            SahabCommand.StopQuestionCapture -> {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putBoolean(KEY_QUESTION_CAPTURE_MODE, false).apply()
                saveStatus("أنهيت وضع تصوير الأسئلة.")
            }
            SahabCommand.OpenChatGPT -> {
                val ok = SahabAccessibilityService.launchApp("com.openai.chatgpt")
                saveStatus(if (ok) "طلبت فتح ChatGPT" else "تعذر فتح ChatGPT من الخلفية؛ افتحه يدوياً ثم تابع الأوامر.")
            }
            is SahabCommand.CallContact -> callContact(command.name)
            SahabCommand.StartDictation -> {
                if (SahabAccessibilityService.hasFocusedTextField()) {
                    dictationMode = true
                    saveStatus("وضع الإملاء مستمر. تكلم بشكل طبيعي، وسأضيف كلامك إلى الحقل. قل: إنهاء الإملاء لإيقافه.")
                } else {
                    saveStatus("اضغط أولاً على حقل الكتابة، ثم قل: ابدأ الإملاء.")
                }
            }
            SahabCommand.StopDictation -> {
                dictationMode = false
                saveStatus("انتهى وضع الإملاء. لن أكتب الكلام العادي بعد الآن.")
            }
            is SahabCommand.BrowserTab -> {
                val packageName = SahabAccessibilityService.currentPackage()
                if (!BrowserTabPolicy.supports(packageName)) {
                    saveStatus("افتح Chrome أو متصفحاً مدعوماً أولاً، ثم أعد أمر التبويب.")
                } else {
                    val before = SahabAccessibilityService.currentScreenSignature()
                    val labels = BrowserTabPolicy.labels(command.action)
                    val clicked = labels.any { SahabAccessibilityService.clickScreenElement(it) }
                    if (!clicked) {
                        saveStatus("لم أجد زر التبويب المطلوب بشكل واضح؛ لم أضغط أي عنصر بديل.")
                    } else {
                        handler.postDelayed({
                            val after = SahabAccessibilityService.currentScreenSignature()
                            val verified = !after.isNullOrBlank() && after != before
                            SahabDiagnostics.record(this, "BROWSER_TAB_ACTION", verified)
                            saveStatus(if (verified) {
                                when (command.action) {
                                    SahabCommand.BrowserTabAction.OPEN_NEW -> "تم فتح علامة تبويب جديدة."
                                    SahabCommand.BrowserTabAction.CLOSE_CURRENT -> "تم إغلاق علامة التبويب الحالية."
                                    SahabCommand.BrowserTabAction.NEXT -> "انتقلت إلى علامة التبويب التالية."
                                    SahabCommand.BrowserTabAction.PREVIOUS -> "عدت إلى علامة التبويب السابقة."
                                }
                            } else {
                                "قبل المتصفح طلب التبويب، لكن لم أتحقق من تغير الشاشة. افحص المتصفح."
                            })
                        }, 700L)
                    }
                }
            }
            SahabCommand.ReturnToPreviousApp -> {
                val previousPackage = SahabAccessibilityService.previousAppPackage()
                if (previousPackage.isNullOrBlank()) {
                    saveStatus("لا يوجد تطبيق سابق حديث يمكن الرجوع إليه.")
                } else {
                    val matches = AppCatalog.findMatches(this, previousPackage, honorSavedChoice = false)
                    when {
                        matches.isEmpty() -> saveStatus("التطبيق السابق لم يعد متاحاً أو لم يعد ظاهراً في قائمة Android.")
                        matches.size > 1 -> saveStatus("وجدت أكثر من نسخة للتطبيق السابق. اختر النسخة المطلوبة من قائمة التطبيقات المثبتة.")
                        else -> {
                            val opened = AppCatalog.launch(this, matches.single())
                            if (opened == null) {
                                saveStatus("تعذر فتح التطبيق السابق في ملفه الأصلي.")
                            } else {
                                saveStatus("طلبت العودة إلى " + opened.label + " · " + opened.profileLabel + ". أتحقق من ظهوره...")
                                handler.postDelayed({
                                    val verified = SahabAccessibilityService.isPackageForeground(opened.packageName)
                                    SahabDiagnostics.record(this, "RETURN_PREVIOUS_APP", verified)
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
            is SahabCommand.Navigate -> {
                val label = when (command.action) {
                    SahabCommand.Navigation.HOME -> "الشاشة الرئيسية"
                    SahabCommand.Navigation.BACK -> "الشاشة السابقة"
                    SahabCommand.Navigation.RECENTS -> "التطبيقات الأخيرة"
                }
                SahabAccessibilityService.navigateVerified(command.action) { accepted, changed ->
                    val event = when (command.action) {
                        SahabCommand.Navigation.HOME -> "NAV_HOME"
                        SahabCommand.Navigation.BACK -> "NAV_BACK"
                        SahabCommand.Navigation.RECENTS -> "NAV_RECENTS"
                    }
                    SahabDiagnostics.record(this, event, accepted && changed)
                    saveStatus(when {
                        !accepted -> "تعذر طلب الانتقال إلى $label."
                        changed -> "انتقلت إلى $label وتم التحقق من تغير الشاشة."
                        else -> "أرسلت أمر الانتقال إلى $label، لكن لم أتحقق من تغير الشاشة. لن أكرر الأمر تلقائياً."
                    })
                }
            }
            is SahabCommand.SystemStatus -> {
                val answer = when (command.kind) {
                    SahabCommand.SystemStatus.Kind.BATTERY -> SystemStatusHelper.batteryStatus(this)
                    SahabCommand.SystemStatus.Kind.TIME -> SystemStatusHelper.currentTime()
                }
                saveStatus(answer)
                speakResults(answer)
            }
            SahabCommand.ShowLearningSummary -> {
                saveStatus(SkillMemory.summary(this))
            }
            SahabCommand.ClearLearningMemory -> {
                SkillMemory.clear(this)
                SahabDiagnostics.record(this, "LEARNING_MEMORY_CLEARED")
                saveStatus("مسحت ذاكرة التعلم المحلية. سيبدأ سحاب جمع أدلة جديدة من الصفر.")
            }
            SahabCommand.ShowDiagnostics -> {
                saveStatus(SahabDiagnostics.recent(this))
            }
            SahabCommand.ClearDiagnostics -> {
                SahabDiagnostics.clear(this)
                saveStatus("مسحت سجل التشخيص المحلي.")
            }
            is SahabCommand.AcademicQuestion -> {
                val answer = AcademicKnowledge.answer(command.query)
                saveStatus("أعددت الإجابة. أقرأها الآن.")
                speakResults(answer, command.query)
            }
            SahabCommand.StopListening -> stopListening()
            SahabCommand.CancelTask -> {
                taskRunning = false
                taskGeneration++
                taskState.cancel()
                TaskCheckpointStore.clear(this)
                if (active) {
                    recognitionResultHandled = false
                    handler.postDelayed({
                        if (active && !recognitionInProgress) startRecognition()
                    }, 200L)
                }
                SahabDiagnostics.record(this, "TASK_CANCELLED")
                saveStatus("ألغيت المهمة الحالية بناءً على طلبك.")
            }
            SahabCommand.Unknown -> {
                if (dictationMode) {
                    val ok = SahabAccessibilityService.appendText(spoken)
                    if (!ok) {
                        dictationMode = false
                        saveStatus("توقف الإملاء لأن حقل الكتابة لم يعد نشطاً.")
                    } else {
                        saveStatus("تمت إضافة الكلام إلى النص.")
                    }
                }
            }
        }
    }

    private fun callContact(name: String) {
        val ordinal = when (name.trim().lowercase().replace(" ", "")) {
            "الاول", "اول", "الاولى", "اولى", "الرقمالاول", "رقم1", "1" -> 0
            "الثاني", "الثانية", "ثاني", "ثانيه", "الرقمثاني", "الرقمالثاني", "رقم2", "2" -> 1
            "الثالث", "الثالثة", "ثالث", "الرقمالثالث", "رقم3", "3" -> 2
            "الرابع", "الرابعة", "رابع", "الرقمالرابع", "رقم4", "4" -> 3
            else -> -1
        }
        if (ordinal >= 0) {
            val contact = PendingContactMemory.get(ordinal)
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove(KEY_PENDING_CONTACT).apply()
            if (contact == null) {
                saveStatus("لا توجد قائمة اختيار حديثة. اطلب الاتصال باسم الشخص أولاً.")
                return
            }
            val opened = SahabAccessibilityService.launchIntent(
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(contact.phone)))
            )
            if (opened) PendingContactMemory.clear()
            saveStatus(if (opened) "جهزت شاشة الاتصال للرقم المختار. راجع الرقم وأكد الاتصال."
                else "تعذر فتح شاشة الاتصال للرقم المختار.")
            return
        }

        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            PendingContactMemory.clear()
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_PENDING_CONTACT, name).apply()
            saveStatus("افتح سحاب وامنحه إذن جهات الاتصال لإكمال طلب الاتصال.")
            return
        }

        getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove(KEY_PENDING_CONTACT).apply()
        val matches = try { ContactLookup.find(this, name) } catch (_: Exception) { emptyList() }
        when (matches.size) {
            0 -> {
                PendingContactMemory.clear()
                saveStatus("لم أجد جهة الاتصال المطلوبة.")
            }
            1 -> {
                PendingContactMemory.clear()
                val contact = matches.first()
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(contact.phone)))
                val opened = SahabAccessibilityService.launchIntent(intent)
                if (opened) {
                    saveStatus("جهزت شاشة الاتصال. راجع الرقم وأكد الاتصال.")
                } else {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                        .putString(KEY_PENDING_CONTACT, name).apply()
                    saveStatus("اضغط إشعار سحاب لفتح شاشة الاتصال.")
                }
            }
            else -> {
                PendingContactMemory.store(matches)
                saveStatus("وجدت عدة أرقام مطابقة. قل: اتصل بالأول أو اتصل بالثاني لاختيار الرقم.")
            }
        }
    }

    private fun adjustBrightness(delta: Int) {
        if (!Settings.System.canWrite(this)) {
            saveStatus("اسمح لسحاب بتعديل إعدادات النظام أولاً")
            return
        }
        val current = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        val percent = BrightnessPolicy.fromSystemValue(current)
        setBrightness(BrightnessPolicy.adjust(percent, delta))
    }

    private fun setBrightness(percent: Int) {
        if (!Settings.System.canWrite(this)) {
            saveStatus("اسمح لسحاب بتعديل إعدادات النظام أولاً")
            return
        }
        val safe = BrightnessPolicy.clampPercent(percent)
        val changed = Settings.System.putInt(
            contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            BrightnessPolicy.toSystemValue(safe)
        )
        saveStatus(if (changed) "مستوى سطوع الشاشة الآن $safe%." else "تعذر تغيير سطوع الشاشة.")
    }

    private fun stopListening() {
        active = false
        recognitionLifecycle.stop()
        dictationMode = false
        taskRunning = false
        taskGeneration++
        taskState.cancel()
        TaskCheckpointStore.clear(this)
        recognitionInProgress = false
        handler.removeCallbacks(restoreRecognitionBeeps)
        restoreSystemVolume()
        handler.removeCallbacksAndMessages(null)
        resetRecognizer()
        resultSpeaker?.stop()
        resultSpeaker?.shutdown()
        resultSpeaker = null
        speechResumeCallback = null
        abandonSpeechAudioFocus()
        saveListening(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun saveStatus(value: String) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_STATUS, value).apply()
        if (active) getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(value))
    }

    private fun saveListening(value: Boolean) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_LISTENING, value).apply()
    }

    private fun buildNotification(message: String = "سحاب يستمع للأوامر الصوتية"): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sahab)
            .setContentTitle("سحاب")
            .setContentText(message.take(120))
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "استماع سحاب", NotificationManager.IMPORTANCE_LOW)
                .apply { description = "إشعار دائم أثناء الاستماع الصوتي" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        active = false
        recognitionLifecycle.stop()
        dictationMode = false
        taskRunning = false
        taskGeneration++
        taskState.cancel()
        recognitionInProgress = false
        handler.removeCallbacks(restoreRecognitionBeeps)
        restoreSystemVolume()
        handler.removeCallbacksAndMessages(null)
        resetRecognizer()
        resultSpeaker?.stop()
        resultSpeaker?.shutdown()
        resultSpeaker = null
        speechResumeCallback = null
        abandonSpeechAudioFocus()
        saveListening(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.sahab.assistant.action.START_LISTENING"
        const val ACTION_STOP = "com.sahab.assistant.action.STOP_LISTENING"
        const val PREFS = "sahab_voice_state"
        const val KEY_LISTENING = "listening"
        const val KEY_LOCAL_ONLY = "local_only"
        const val KEY_STATUS = "last_status"
        const val KEY_PENDING_CONTACT = "pending_contact_name"
        const val KEY_QUESTION_CAPTURE_MODE = "question_capture_mode"
        private const val CHANNEL_ID = "sahab_voice"
        private const val NOTIFICATION_ID = 204
    }
}
