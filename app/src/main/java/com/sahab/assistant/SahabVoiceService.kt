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
import android.speech.SpeechRecognizer

class SahabVoiceService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val stateStore by lazy(LazyThreadSafetyMode.NONE) {
        VoiceServiceStateStore(this, PREFS, CHANNEL_ID, NOTIFICATION_ID)
    }
    private var active = false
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
        VoiceServiceNotifications.createChannel(this, CHANNEL_ID)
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
            val notification = VoiceServiceNotifications.build(this, CHANNEL_ID)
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

    private fun executePlan(plan: SahabTaskPlan) {
        if (!taskState.start(plan.actions.size)) return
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
            if (!taskState.isActive() || generation != taskGeneration) return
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
            if (!active || !taskState.isActive() || generation != taskGeneration) {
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
                            if (!taskState.isActive() || generation != taskGeneration) return@postDelayed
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
                            if (!taskState.isActive() || generation != taskGeneration) return@clickScreenElementVerified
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
                            if (!taskState.isActive() || generation != taskGeneration) return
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
                                if (!taskState.isActive() || generation != taskGeneration) return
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
                                    if (!taskState.isActive() || generation != taskGeneration) return@postDelayed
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
                            if (!taskState.isActive() || generation != taskGeneration) return@postDelayed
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
                            if (!taskState.isActive() || generation != taskGeneration) return@postDelayed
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
                            if (!taskState.isActive() || generation != taskGeneration) return@postDelayed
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
