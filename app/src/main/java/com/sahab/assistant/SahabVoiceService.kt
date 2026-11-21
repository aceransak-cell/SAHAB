package com.sahab.assistant

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.speech.SpeechRecognizer

class SahabVoiceService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val stateStore by lazy(LazyThreadSafetyMode.NONE) {
        VoiceServiceStateStore(this, PREFS, CHANNEL_ID, NOTIFICATION_ID)
    }
    private var active = false
    private var pushToTalkSession = false
    private var pushToTalkReleaseRequested = false
    private var pendingPushToTalkResult = ""
    private var dictationMode = false
    private var taskGeneration = 0L
    private var interruptedTaskNotice: String? = null
    private val taskState = TaskExecutionState()
    private val recognitionLifecycle = RecognitionLifecycle()
    private var recognizerGeneration = 0L
    private var recognitionInProgress = false
    private var recognitionResultHandled = false
    private var lastPartialTranscript = ""
    private var lastVoiceLevelWriteAt = 0L
    private var consecutiveStartupFailures = 0
    private var consecutiveWatchdogTimeouts = 0
    private var consecutiveLanguageUnavailableFailures = 0
    private val restartRecognition = Runnable {
        if (active && !recognitionInProgress) startRecognition()
    }
    private val recognitionWatchdog = Runnable {
        if (active && recognitionInProgress) {
            recognitionInProgress = false
            consecutiveWatchdogTimeouts++
            recognitionLifecycle.markBackoff()
            resetRecognizer()
            if (pushToTalkSession && pushToTalkReleaseRequested) {
                completePressToTalk()
            } else {
                saveStatus("تأخر رد محرك Android؛ أعيد إنشاء جلسة الاستماع (المحاولة $consecutiveWatchdogTimeouts)...")
                scheduleRecognitionRestart(RecognitionRetryPolicy.watchdogDelayMs(consecutiveWatchdogTimeouts))
            }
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
        VoiceServiceNotifications.createChannel(this, CHANNEL_ID)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopListening()
                return START_NOT_STICKY
            }
            ACTION_PRESS_TO_TALK_START -> startListening(pushToTalk = true)
            ACTION_PRESS_TO_TALK_END -> finishPressToTalk()
            ACTION_START, null -> startListening()
        }
        return START_STICKY
    }

    private fun startListening(pushToTalk: Boolean = false) {
        if (active) {
            if (pushToTalk) {
                try {
                    val notification = VoiceServiceNotifications.build(this, CHANNEL_ID)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                    pushToTalkSession = true
                    pushToTalkReleaseRequested = false
                    saveListening(true)
                    if (!recognitionInProgress) startRecognition()
                } catch (error: Exception) {
                    saveStatus("تعذر إعادة تشغيل الميكروفون. حاول مرة أخرى.")
                }
            }
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            saveStatus("إذن الميكروفون غير متاح. افتح سحاب وامنح الإذن.")
            stopSelf()
            return
        }
        try {
            val notification = VoiceServiceNotifications.build(this, CHANNEL_ID)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            active = true
            pushToTalkSession = pushToTalk
            pushToTalkReleaseRequested = false
            pendingPushToTalkResult = ""
            recognitionLifecycle.activate()
            saveListening(true)
            saveStatus("سحاب يستمع في الخلفية")
            startRecognition()
            interruptedTaskNotice?.let { notice ->
                handler.postDelayed({ if (active) saveStatus(notice) }, 1400L)
                interruptedTaskNotice = null
            }
        } catch (error: SecurityException) {
            Log.e(TAG, "Android denied microphone foreground-service startup", error)
            saveStatus("منع Android تشغيل الميكروفون في الخلفية. افتح سحاب وابدأ الاستماع من جديد.")
            stopSelf()
        } catch (error: Exception) {
            Log.e(TAG, "Voice foreground-service startup failed", error)
            saveStatus("تعذر تشغيل الاستماع المستمر على هذا الجهاز")
            stopSelf()
        }
    }

    private val speechEngine by lazy(LazyThreadSafetyMode.NONE) {
        AndroidSpeechRecognitionEngine(this)
    }

    private fun startRecognition() {
        if (!active || recognitionInProgress || !recognitionLifecycle.beginSession()) return

        val generation = ++recognizerGeneration
        recognitionInProgress = true
        recognitionResultHandled = false
        lastPartialTranscript = ""
        handler.removeCallbacks(recognitionWatchdog)

        val started = speechEngine.start(object : AndroidSpeechRecognitionEngine.Listener {
            override fun onReady() {
                if (!isCurrentRecognition(generation)) return
                recognitionLifecycle.markListening()
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putFloat(KEY_VOICE_LEVEL, 0f).apply()
                consecutiveStartupFailures = 0
                consecutiveLanguageUnavailableFailures = 0
                saveStatusQuietly("سحاب يستمع عبر خدمة التعرف الصوتي في Android.")
                refreshRecognitionWatchdog(RECOGNITION_WATCHDOG_MS)
            }

            override fun onBeginning() {
                if (!isCurrentRecognition(generation)) return
                consecutiveWatchdogTimeouts = 0
                refreshRecognitionWatchdog(RECOGNITION_WATCHDOG_MS)
            }
            override fun onLevelChanged(rmsDb: Float) {
                if (!isCurrentRecognition(generation)) return
                val now = System.currentTimeMillis()
                if (now - lastVoiceLevelWriteAt < 160L) return
                lastVoiceLevelWriteAt = now
                getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putFloat(KEY_VOICE_LEVEL, ((rmsDb + 2f) / 14f).coerceIn(0f, 1f))
                    .apply()
            }


            override fun onEnd() {
                if (!isCurrentRecognition(generation)) return
                recognitionLifecycle.markFinalizing()
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putFloat(KEY_VOICE_LEVEL, 0f).apply()
                refreshRecognitionWatchdog(RECOGNITION_FINAL_TIMEOUT_MS)
            }

            override fun onPartial(text: String) {
                if (!isCurrentRecognition(generation) || recognitionResultHandled) return
                // Keep partial hypotheses in memory only; do not persist or expose
                // live speech text in the notification/status preference.
                if (text != lastPartialTranscript) {
                    lastPartialTranscript = text
                    // Temporary in-app preview only. It is broadcast to the
                    // foreground UI and cleared when the finger is released;
                    // it is never written to preferences, files, or diagnostics.
                    if (pushToTalkSession) publishLiveTranscript(text)
                }
                refreshRecognitionWatchdog(RECOGNITION_WATCHDOG_MS)
            }

            override fun onResult(text: String) {
                handler.post {
                    if (!isCurrentRecognition(generation) || recognitionResultHandled) return@post
                    recognitionResultHandled = true
                    recognitionInProgress = false
                    recognitionLifecycle.markCompleted()
                    consecutiveStartupFailures = 0
                    consecutiveWatchdogTimeouts = 0
                    consecutiveLanguageUnavailableFailures = 0
                    handler.removeCallbacks(recognitionWatchdog)
                    lastPartialTranscript = ""
                    if (pushToTalkSession) {
                        pendingPushToTalkResult = text
                        if (pushToTalkReleaseRequested) completePressToTalk()
                    } else {
                        if (text.isNotBlank()) handleRecognizedText(text)
                        else saveStatusQuietly("لم تصلني نتيجة واضحة؛ أعود للاستماع...")
                        scheduleRecognitionRestart(RECOGNITION_RESTART_DELAY_MS)
                    }
                }
            }

            override fun onError(error: Int) {
                handler.post {
                    if (!isCurrentRecognition(generation) || recognitionResultHandled) return@post
                    recognitionResultHandled = true
                    recognitionInProgress = false
                    handler.removeCallbacks(recognitionWatchdog)

                    // If the user has released the microphone, preserve the
                    // latest in-memory partial hypothesis as a fallback when
                    // Android terminates recognition without a final result.
                    if (pushToTalkSession && pushToTalkReleaseRequested) {
                        completePressToTalk()
                        return@post
                    }
                    lastPartialTranscript = ""
                    if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED) {
                        stopListening()
                        saveStatus("مزود التعرف الصوتي في Android لا يدعم العربية. اختر مزوداً يدعم العربية أو ثبّت حزمة التعرف العربية ثم أعد الاستماع.")
                        return@post
                    }
                    if (error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) {
                        consecutiveLanguageUnavailableFailures++
                        recognitionLifecycle.markBackoff()
                        resetRecognizer()
                        if (consecutiveLanguageUnavailableFailures >= RecognitionRetryPolicy.MAX_LANGUAGE_UNAVAILABLE_FAILURES) {
                            stopListening()
                            saveStatus("تعذر تحميل نموذج التعرف العربي بعد ثلاث محاولات. تحقق من اتصال الإنترنت وتنزيل اللغة العربية في خدمة التعرف الصوتي بالنظام، ثم أعد الاستماع.")
                            return@post
                        }
                        saveStatus("نموذج العربية غير متاح مؤقتاً؛ إعادة المحاولة $consecutiveLanguageUnavailableFailures من ${RecognitionRetryPolicy.MAX_LANGUAGE_UNAVAILABLE_FAILURES}.")
                        scheduleRecognitionRestart(
                            RecognitionRetryPolicy.languageUnavailableDelayMs(consecutiveLanguageUnavailableFailures)
                        )
                        return@post
                    }
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        stopListening()
                        saveStatus("إذن الميكروفون غير متاح لخدمة التعرف في Android. امنح سحاب الإذن ثم أعد التشغيل.")
                        return@post
                    }

                    recognitionLifecycle.markBackoff()
                    RecognitionErrorPolicy.failureMessage(error)?.let(::saveStatus)
                    resetRecognizer()
                    val delay = RecognitionErrorPolicy.retryDelayMs(
                        error,
                        RECOGNITION_RESTART_DELAY_MS
                    )
                    scheduleRecognitionRestart(delay)
                }
            }
        })

        if (!started) {
            recognitionInProgress = false
            recognitionResultHandled = true
            recognitionLifecycle.markBackoff()
            val startupMessage = when (speechEngine.lastStartFailure) {
                AndroidSpeechRecognitionEngine.StartFailure.SERVICE_UNAVAILABLE ->
                    "لم يجد Android خدمة تعرف صوتي مفعّلة. فعّل مزود التعرف الصوتي في إعدادات الهاتف."
                AndroidSpeechRecognitionEngine.StartFailure.SECURITY ->
                    "رفض Android صلاحية بدء جلسة التعرف الصوتي. تحقق من إذن الميكروفون."
                AndroidSpeechRecognitionEngine.StartFailure.START_EXCEPTION ->
                    "تعذر إنشاء جلسة التعرف الصوتي أو تشغيلها. سأعيد المحاولة."
                AndroidSpeechRecognitionEngine.StartFailure.NONE ->
                    "تعذر بدء جلسة التعرف الصوتي لسبب غير محدد. سأعيد المحاولة."
            }
            consecutiveStartupFailures++
            saveStatus("$startupMessage (المحاولة $consecutiveStartupFailures)")
            scheduleRecognitionRestart(RecognitionRetryPolicy.startupDelayMs(consecutiveStartupFailures))
            return
        }

        refreshRecognitionWatchdog(RECOGNITION_START_TIMEOUT_MS)
    }

    private fun finishPressToTalk() {
        if (!pushToTalkSession) return
        pushToTalkReleaseRequested = true
        if (recognitionInProgress) {
            speechEngine.finishUtterance()
            refreshRecognitionWatchdog(RECOGNITION_FINAL_TIMEOUT_MS)
        } else {
            completePressToTalk()
        }
    }

    private fun completePressToTalk() {
        handler.removeCallbacks(restartRecognition)
        handler.removeCallbacks(recognitionWatchdog)
        // Prefer Android's final result. If the provider ends the session
        // with an error/watchdog after the user releases, use the latest
        // partial hypothesis captured during this same press-to-talk session.
        val recognizedText = pendingPushToTalkResult.trim()
            .ifBlank { lastPartialTranscript.trim() }
        pendingPushToTalkResult = ""
        if (recognizedText.isNotBlank()) handleRecognizedText(recognizedText)
        pushToTalkSession = false
        pushToTalkReleaseRequested = false
        lastPartialTranscript = ""
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_LISTENING, false)
            .putFloat(KEY_VOICE_LEVEL, 0f)
            .apply()
        publishLiveTranscript("")
        stopForeground(STOP_FOREGROUND_REMOVE)
        // Keep the service instance alive long enough for any command/task
        // just handed to VoiceInputRouter to finish. A later press starts
        // another foreground recognition session.
    }

    private fun publishLiveTranscript(text: String) {
        sendBroadcast(
            Intent(ACTION_LIVE_TRANSCRIPT)
                .setPackage(packageName)
                .putExtra(EXTRA_LIVE_TRANSCRIPT, text)
        )
    }

    private fun refreshRecognitionWatchdog(delayMs: Long) {
        handler.removeCallbacks(recognitionWatchdog)
        handler.postDelayed(recognitionWatchdog, delayMs)
    }

    private fun isCurrentRecognition(generation: Long): Boolean =
        active && recognitionInProgress && recognizerGeneration == generation

    private val voiceInputRouter by lazy(LazyThreadSafetyMode.NONE) {
        VoiceInputRouter(
            this,
            ::saveStatus,
            { dictationMode },
            { enabled -> dictationMode = enabled },
            { taskState.isActive() },
            ::executePlan,
            ::executeCommand
        )
    }

    private fun handleRecognizedText(spoken: String) {
        lastPartialTranscript = ""
        voiceInputRouter.handle(spoken)
    }

    private fun scheduleRecognitionRestart(delayMs: Long) {
        if (!active) return
        recognitionLifecycle.markBackoff()
        handler.removeCallbacks(restartRecognition)
        handler.postDelayed(restartRecognition, delayMs)
    }

    private fun resetRecognizer() {
        recognizerGeneration++
        recognitionInProgress = false
        recognitionResultHandled = true
        handler.removeCallbacks(recognitionWatchdog)
        speechEngine.stop()
    }

    private fun saveStatusQuietly(value: String) = stateStore.saveStatusQuietly(value)

    private val taskPlanExecutor by lazy(LazyThreadSafetyMode.NONE) {
        VoiceTaskPlanExecutor(
            context = this,
            handler = handler,
            taskState = taskState,
            isServiceActive = { active },
            isCurrentTask = { generation ->
                taskState.isActive() && generation == taskGeneration
            },
            nextTaskGeneration = { ++taskGeneration },
            saveStatus = ::saveStatus,
            executeCommand = ::executeCommand,
            searchCurrentApp = ::searchCurrentApp,
            openWebUrl = ::openWebUrl
        )
    }

    private fun executePlan(plan: SahabTaskPlan) {
        taskPlanExecutor.execute(plan)
    }

    private val currentAppSearch by lazy(LazyThreadSafetyMode.NONE) {
        VoiceCurrentAppSearch(this, handler, taskState) { generation ->
            taskState.isActive() && generation == taskGeneration
        }
    }

    private fun searchCurrentApp(
        query: String,
        generation: Long,
        retryBudget: Int,
        completion: (String, Boolean) -> Unit
    ) {
        currentAppSearch.search(query, generation, retryBudget, completion)
    }

    private val externalNavigation by lazy(LazyThreadSafetyMode.NONE) {
        VoiceExternalNavigation(this)
    }

    private fun openWebUrl(url: String): Boolean =
        externalNavigation.openWebUrl(url)

    private fun launchMusicSearch(command: SahabCommand.PlayMusic): Boolean =
        externalNavigation.launchMusicSearch(command)

    private val commandExecutor by lazy(LazyThreadSafetyMode.NONE) {
        VoiceCommandExecutor(
            context = this,
            handler = handler,
            taskState = taskState,
            isDictationMode = { dictationMode },
            setDictationMode = { dictationMode = it },
            isActive = { active },
            isRecognitionInProgress = { recognitionInProgress },
            setRecognitionResultHandled = { recognitionResultHandled = it },
            incrementTaskGeneration = { taskGeneration++ },
            saveStatus = ::saveStatus,
            setBrightness = ::setBrightness,
            adjustBrightness = ::adjustBrightness,
            callContact = ::callContact,
            launchMusicSearch = ::launchMusicSearch,
            stopListening = ::stopListening,
            startRecognition = ::startRecognition
        )
    }

    private fun executeCommand(command: SahabCommand, spoken: String) {
        commandExecutor.execute(command, spoken)
    }

    private val contactController by lazy(LazyThreadSafetyMode.NONE) {
        VoiceContactController(this, ::saveStatus)
    }

    private fun callContact(name: String) {
        contactController.call(name)
    }

    private val brightnessController by lazy(LazyThreadSafetyMode.NONE) {
        VoiceBrightnessController(this, ::saveStatus)
    }

    private fun adjustBrightness(delta: Int) {
        brightnessController.adjust(delta)
    }

    private fun setBrightness(percent: Int) {
        brightnessController.set(percent)
    }

    private fun stopListening() {
        active = false
        pushToTalkSession = false
        pushToTalkReleaseRequested = false
        pendingPushToTalkResult = ""
        publishLiveTranscript("")
        recognitionLifecycle.stop()
        dictationMode = false
        taskGeneration++
        taskState.cancel()
        TaskCheckpointStore.clear(this)
        recognitionInProgress = false
        handler.removeCallbacksAndMessages(null)
        resetRecognizer()
        saveListening(false)
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putFloat(KEY_VOICE_LEVEL, 0f).apply()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun saveStatus(value: String) = stateStore.saveStatus(value, active)

    private fun saveListening(value: Boolean) = stateStore.saveListening(value)

    override fun onDestroy() {
        active = false
        recognitionLifecycle.stop()
        dictationMode = false
        taskGeneration++
        taskState.cancel()
        recognitionInProgress = false
        handler.removeCallbacksAndMessages(null)
        resetRecognizer()
        saveListening(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "SahabVoiceService"
        const val ACTION_START = "com.sahab.assistant.action.START_LISTENING"
        const val ACTION_STOP = "com.sahab.assistant.action.STOP_LISTENING"
        const val ACTION_PRESS_TO_TALK_START = "com.sahab.assistant.action.PRESS_TO_TALK_START"
        const val ACTION_PRESS_TO_TALK_END = "com.sahab.assistant.action.PRESS_TO_TALK_END"
        const val ACTION_LIVE_TRANSCRIPT = "com.sahab.assistant.action.LIVE_TRANSCRIPT"
        const val EXTRA_LIVE_TRANSCRIPT = "live_transcript"
        const val PREFS = "sahab_voice_state"
        const val KEY_LISTENING = "listening"
        const val KEY_LOCAL_ONLY = "local_only"
        const val KEY_LOCAL_ONLY_INITIALIZED = "local_only_initialized"
        const val KEY_STATUS = "last_status"
        const val KEY_UI_PANEL = "ui_panel"
        const val KEY_VOICE_LEVEL = "voice_level"
        const val KEY_PENDING_CONTACT = "pending_contact_name"
        const val KEY_QUESTION_CAPTURE_MODE = "question_capture_mode"
        private const val RECOGNITION_START_TIMEOUT_MS = 15000L
        private const val RECOGNITION_WATCHDOG_MS = 45000L
        private const val RECOGNITION_FINAL_TIMEOUT_MS = 20000L
        private const val RECOGNITION_RESTART_DELAY_MS = 350L
        private const val CHANNEL_ID = "sahab_voice"
        private const val NOTIFICATION_ID = 204
    }
}
