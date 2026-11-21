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
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.SpeechRecognizer

class SahabVoiceService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var active = false
    private var dictationMode = false
    private var taskRunning = false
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
            saveStatus("تأخر رد محرك Android؛ أعيد إنشاء جلسة الاستماع (المحاولة $consecutiveWatchdogTimeouts)...")
            resetRecognizer()
            scheduleRecognitionRestart(RecognitionRetryPolicy.watchdogDelayMs(consecutiveWatchdogTimeouts))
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
                if (text != lastPartialTranscript) lastPartialTranscript = text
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
                    if (text.isNotBlank()) handleRecognizedText(text)
                    else saveStatusQuietly("لم تصلني نتيجة واضحة؛ أعود للاستماع...")
                    scheduleRecognitionRestart(RECOGNITION_RESTART_DELAY_MS)
                }
            }

            override fun onError(error: Int) {
                handler.post {
                    if (!isCurrentRecognition(generation) || recognitionResultHandled) return@post
                    recognitionResultHandled = true
                    recognitionInProgress = false
                    handler.removeCallbacks(recognitionWatchdog)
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
                    if (error != SpeechRecognizer.ERROR_NO_MATCH &&
                        error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ) {
                        val failureMessage = when (error) {
                            SpeechRecognizer.ERROR_AUDIO ->
                                "تعذر على مزود التعرف الوصول إلى الصوت من الميكروفون. تحقق من أذونات الميكروفون وعدم استخدامه حصرياً من تطبيق آخر."
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "انقطع الاتصال بخدمة التعرف الصوتي أو انتهت مهلة الشبكة. سأعيد المحاولة."
                            SpeechRecognizer.ERROR_SERVER ->
                                "أعاد خادم التعرف الصوتي خطأ. تحقق من مزود Android وحاول مجدداً."
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                                "محرك التعرف مشغول بجلسة أخرى؛ أنتظر حتى يصبح متاحاً."
                            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS ->
                                "فرض مزود التعرف مهلة بسبب كثرة الطلبات؛ سأبطئ إعادة المحاولة."
                            SpeechRecognizer.ERROR_CLIENT ->
                                "أنهى Android جلسة التعرف من جهة العميل؛ سأعيد إنشاء الجلسة."
                            else ->
                                "تعثر محرك Android (رمز $error)؛ سأعيد محاولة الاستماع."
                        }
                        saveStatus(failureMessage)
                    }
                    resetRecognizer()
                    val delay = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> RECOGNITION_RESTART_DELAY_MS
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1800L
                        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> 5000L
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> 6000L
                        else -> 1200L
                    }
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

    private fun refreshRecognitionWatchdog(delayMs: Long) {
        handler.removeCallbacks(recognitionWatchdog)
        handler.postDelayed(recognitionWatchdog, delayMs)
    }

    private fun isCurrentRecognition(generation: Long): Boolean =
        active && recognitionInProgress && recognizerGeneration == generation

    private fun handleRecognizedText(spoken: String) {
        lastPartialTranscript = ""
        if (spoken.isNotBlank()) {
            val dictationWasActive = dictationMode
            val focusedFieldAvailable = !dictationWasActive ||
                SahabAccessibilityService.hasFocusedTextField()
            if (dictationWasActive && !focusedFieldAvailable) {
                dictationMode = false
                saveStatus("انتهى الإملاء لأن حقل الكتابة لم يعد نشطاً.")
            }
            // Listening is explicitly started by the user from the app or
            // Android Assist. A wake word is optional, not a gate: documented
            // commands such as "افتح يوتيوب" must not be silently discarded.
            val commandInput = DictationModePolicy.stripWakePrefix(spoken)
            if (!dictationWasActive) {
                val uiAction = VoiceUiCommand.parse(commandInput)
                if (uiAction != null) {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                        .putString(KEY_UI_PANEL, uiAction.panel)
                        .apply()
                    saveStatus(when (uiAction) {
                        VoiceUiCommand.Action.HIDE -> "أخفيت أدوات الواجهة. يمكنك استدعاؤها صوتياً متى احتجتها."
                        VoiceUiCommand.Action.SHOW_TOOLS -> "أظهرت أدوات سحاب."
                        VoiceUiCommand.Action.SHOW_SETTINGS -> "فتحت لوحة الإعدادات."
                        VoiceUiCommand.Action.SHOW_LEARNING -> "أظهرت لوحة ذاكرة التعلم."
                        VoiceUiCommand.Action.SHOW_DIAGNOSTICS -> "أظهرت لوحة التشخيص."
                    })
                    return
                }
            }
            if (commandInput.isBlank()) {
                saveStatus("تفضل، أنا أسمعك.")
                return
            }
            val interpretation = SahabBrain.interpret(commandInput)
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
                            executeCommand(interpretation.command, commandInput)
                        }
                    }
                }
            }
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
        recognitionInProgress = false
        recognitionResultHandled = true
        handler.removeCallbacks(recognitionWatchdog)
        speechEngine.stop()
    }

    private fun saveStatusQuietly(value: String) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_STATUS, value).apply()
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
        var lastTypedPackage = ""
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
                    is SahabTaskAction.ClickScreenElement -> "TASK_CLICK_ELEMENT|$packageName|${action.target}"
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
                            if (verified && index + 1 < plan.actions.size) {
                                saveStatus("ظهر تطبيق ${installed.label}. أنتقل الآن إلى العنصر المطلوب...")
                                runStep(index + 1)
                            } else {
                                finish(if (verified) "فتحت تطبيق ${installed.label} وتأكدت من ظهوره."
                                    else "أرسلت طلب فتح ${installed.label}، لكن لم أتحقق من ظهوره في المقدمة.", verified)
                            }
                        }, 1100L)
                    }
                }
                is SahabTaskAction.ClickScreenElement -> {
                    if (!SahabAccessibilityService.isEnabled()) {
                        finish("خدمة إمكانية الوصول غير مفعلة؛ لا أستطيع التنقل داخل التطبيق بأمان.")
                    } else if (!SahabAccessibilityService.isPackageForeground(SahabAccessibilityService.currentPackage().orEmpty())) {
                        finish("لم أتحقق من أن التطبيق المطلوب ما زال في المقدمة؛ أوقفت النقر.")
                    } else {
                        saveStatus("أبحث عن العنصر الظاهر: ${action.target}...")
                        SahabAccessibilityService.clickScreenElementVerified(action.target) { accepted, changed ->
                            if (!taskRunning || generation != taskGeneration) return@clickScreenElementVerified
                            SahabDiagnostics.record(this, "IN_APP_NAVIGATION", accepted && changed)
                            when {
                                !accepted -> finish("لم أجد عنصراً ظاهراً وفريداً باسم ${action.target}. لم أنقر على عنصر بديل.")
                                changed -> finish("انتقلت داخل التطبيق إلى ${action.target} وتغيرت الشاشة.")
                                else -> finish("قبل التطبيق النقر على ${action.target}، لكن لم أتحقق من تغير الشاشة.")
                            }
                        }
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
                        lastTypedPackage = SahabAccessibilityService.currentPackage().orEmpty()
                        saveStatus("كتبت النص. أتحقق من ظهوره في الحقل...")
                        handler.postDelayed({
                            if (!taskRunning || generation != taskGeneration) return@postDelayed
                            val actualText = SahabAccessibilityService.readFocusedFieldText().orEmpty().trim()
                            val expectedText = action.text.trim()
                            val sameApp = SahabAccessibilityService.currentPackage() == lastTypedPackage
                            val verified = sameApp && actualText == expectedText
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
                    // A task may send only the exact text it typed in the same app.
                    // If the user navigated elsewhere or the field changed, stop.
                    val targetPackage = SahabAccessibilityService.currentPackage().orEmpty()
                    val focusedText = SahabAccessibilityService.readFocusedFieldText()
                        .orEmpty().trim()
                    if (lastTypedText.isBlank() || lastTypedPackage.isBlank() ||
                        targetPackage.isBlank() || targetPackage != lastTypedPackage ||
                        focusedText.isBlank() || focusedText != lastTypedText.trim()
                    ) {
                        finish("لم أرسل شيئاً؛ لم أتحقق من أن النص الحالي هو النص الذي كتبته هذه المهمة في التطبيق نفسه.")
                        return
                    }

                    // Sending is irreversible. Never retry automatically.
                    val sendKey = "SEND|$targetPackage|$focusedText"
                    if (!RecentActionGuard.allow(sendKey)) {
                        finish("تجاهلت محاولة إرسال مكررة خلال ثوانٍ قليلة لحماية المحادثة.")
                        return
                    }
                    val textToVerify = focusedText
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
                            val textAppeared = textToVerify.isNotBlank() &&
                                SahabAccessibilityService.screenContainsText(textToVerify)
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
            val uri = Uri.parse(url)
            // Prefer a uniquely identified installed app for links whose host or
            // custom scheme appears in the device-derived catalog. The package-
            // scoped ACTION_VIEW still has to match a real Android intent filter.
            val catalogPackages = AppNavigationCatalog.packagesFor(uri)
            if (catalogPackages.isNotEmpty()) {
                val installedPackages = AppCatalog.installedApps(this)
                    .asSequence()
                    .map { it.packageName }
                    .filter { it in catalogPackages }
                    .distinct()
                    .toList()
                if (installedPackages.size == 1) {
                    val appIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                        setPackage(installedPackages.single())
                        addCategory(Intent.CATEGORY_BROWSABLE)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    try {
                        startActivity(appIntent)
                        return true
                    } catch (_: Exception) {
                        // The package-level dump is only a hint. If the exact URI
                        // is not accepted by that app, let Android resolve it.
                    }
                }
            }

            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            SahabAccessibilityService.launchIntent(intent)
        } catch (_: Exception) {
            false
        }
    }

    private fun launchMusicSearch(command: SahabCommand.PlayMusic): Boolean {
        val encoded = Uri.encode(command.query)
        val youtubeUri = Uri.parse("https://music.youtube.com/search?q=$encoded")
        val spotifyUri = Uri.parse("spotify:search:$encoded")
        // Respect an explicitly requested provider. Cross-provider fallback is
        // allowed only for AUTO so SAHAB never silently opens a different app.
        val candidates = when (command.provider) {
            SahabCommand.MusicProvider.SPOTIFY -> listOf(
                "com.spotify.music" to spotifyUri
            )
            SahabCommand.MusicProvider.YOUTUBE_MUSIC -> listOf(
                "com.google.android.apps.youtube.music" to youtubeUri
            )
            SahabCommand.MusicProvider.AUTO -> listOf(
                "com.google.android.apps.youtube.music" to youtubeUri,
                "com.spotify.music" to spotifyUri
            )
        }
        for ((packageName, uri) in candidates) {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                startActivity(intent)
                SahabDiagnostics.record(this, "MUSIC_SEARCH_LAUNCHED", true)
                return true
            } catch (_: Exception) {
                // Try the next installed provider. Do not claim playback started.
            }
        }
        SahabDiagnostics.record(this, "MUSIC_SEARCH_LAUNCHED", false)
        return false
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
                SahabDiagnostics.record(this, "EXPLICIT_SEND", accepted)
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
                    SahabDiagnostics.record(this, "EXPLICIT_SEND_VERIFIED", verified)
                    saveStatus(
                        if (verified) "تم الإرسال وظهر النص في شاشة التطبيق."
                        else "نُفذت ضغطة الإرسال مرة واحدة، لكن تعذر التحقق من ظهور الرسالة. راجع التطبيق؛ لن أعيد الإرسال تلقائياً."
                    )
                }, 900L)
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
            is SahabCommand.PlayMusic -> {
                val opened = launchMusicSearch(command)
                val provider = when (command.provider) {
                    SahabCommand.MusicProvider.SPOTIFY -> "Spotify"
                    SahabCommand.MusicProvider.YOUTUBE_MUSIC -> "YouTube Music"
                    SahabCommand.MusicProvider.AUTO -> "تطبيق الموسيقى المتاح"
                }
                saveStatus(
                    if (opened) "فتحت البحث عن ${command.query} في $provider. اختر النتيجة لبدء التشغيل."
                    else "لم أتمكن من فتح تطبيق موسيقى يدعم البحث عن ${command.query}."
                )
            }
            SahabCommand.ReadScreen -> {
                SahabDiagnostics.record(this, "SCREEN_READ_REQUESTED")
                saveStatus("ألتقط الشاشة وأحلل النصوص العربية محلياً...")
                SahabAccessibilityService.readScreenWithOcr { result ->
                    saveStatus(if (result.isBlank()) "لم أستخرج نصاً واضحاً من الشاشة." else result)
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
                    saveStatus("النتائج الظاهرة: $spokenResults")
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
                saveStatus(answer)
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
        handler.removeCallbacksAndMessages(null)
        resetRecognizer()
        saveListening(false)
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putFloat(KEY_VOICE_LEVEL, 0f).apply()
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
        handler.removeCallbacksAndMessages(null)
        resetRecognizer()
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
