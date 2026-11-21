package com.sahab.assistant

import android.content.Context
import android.os.Handler

/**
 * Runs a planned multi-step task with bounded retries, checkpoints, duplicate
 * action guards, and evidence-based learning outcomes.
 */
internal class VoiceTaskPlanExecutor(
    private val context: Context,
    private val handler: Handler,
    private val taskState: TaskExecutionState,
    private val isServiceActive: () -> Boolean,
    private val isCurrentTask: (Long) -> Boolean,
    private val nextTaskGeneration: () -> Long,
    private val saveStatus: (String) -> Unit,
    private val executeCommand: (SahabCommand, String) -> Unit,
    private val searchCurrentApp: (String, Long, Int, (String, Boolean) -> Unit) -> Unit,
    private val openWebUrl: (String) -> Boolean
) {

    fun execute(plan: SahabTaskPlan) {
        val lifecycle = VoiceTaskLifecycleManager(
            context,
            taskState,
            isCurrentTask,
            nextTaskGeneration,
            saveStatus
        )
        val session = lifecycle.begin(plan) ?: return
        val generation = session.generation
        val adaptiveRetryBudget = session.adaptiveRetryBudget
        var lastTypedText = ""
        var lastTypedPackage = ""
        var fieldAttempts = 0
        val guardedActionSteps = mutableSetOf<Int>()
        val stepRunner = VoiceTaskStepRunner(context, taskState)

        fun finish(message: String, succeeded: Boolean? = null) {
            lifecycle.finish(session, message, succeeded)
        }

        val searchHandler = VoiceTaskSearchHandler(
            context,
            handler,
            taskState,
            isCurrentTask,
            searchCurrentApp,
            saveStatus
        )

        fun runStep(index: Int) {
            taskState.resumed()
            if (!isServiceActive() || !isCurrentTask(generation)) {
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
            if (!stepRunner.prepare(plan, index, guardedActionSteps, ::finish)) return
            when (action) {
                SahabTaskAction.OpenChatGPT -> {
                    val matches = AppCatalog.findMatches(context, "شات جي بي تي")
                    val installed = matches.singleOrNull()
                    val opened = if (installed == null) null else AppCatalog.launch(context, "شات جي بي تي")
                    if (installed == null && matches.size > 1) {
                        finish("وجدت أكثر من نسخة من ChatGPT. اختر النسخة المطلوبة من زر التطبيقات المثبتة ثم أعد الأمر.")
                    } else if (opened != null) {
                        saveStatus("أرسلت طلب فتح ChatGPT. أتحقق من ظهوره...")
                        handler.postDelayed({
                            if (!isCurrentTask(generation)) return@postDelayed
                            if (SahabAccessibilityService.isPackageForeground(opened.packageName)) {
                                SahabDiagnostics.record(context, "CHATGPT_LAUNCH", true)
                                saveStatus("ظهر تطبيق ChatGPT. أنتظر خانة الرسالة...")
                                runStep(index + 1)
                            } else {
                                SahabDiagnostics.record(context, "CHATGPT_LAUNCH", false)
                                finish("تم العثور على ChatGPT، لكن لم أتحقق من ظهوره في المقدمة. لم أكتب أو أرسل شيئاً.")
                            }
                        }, 1300L)
                    } else {
                        finish("لم أجد تطبيق ChatGPT مثبتاً أو تعذر تشغيله. لم أفتح المتصفح تلقائياً.")
                    }
                }
                is SahabTaskAction.OpenInstalledApp -> {
                    val matches = AppCatalog.findMatches(context, action.spokenName)
                    val installed = matches.singleOrNull()
                    if (installed == null && matches.size > 1) {
                        finish("وجدت أكثر من تطبيق مطابق: ${matches.take(5).joinToString("، ") { it.label }}. استخدم زر التطبيقات المثبتة واختر التطبيق المقصود.")
                    } else if (installed == null) {
                        finish("لم أجد تطبيقاً مثبتاً باسم ${action.spokenName}. لم أفتح المتصفح.")
                    } else {
                        val opened = AppCatalog.launch(context, action.spokenName)
                        if (opened == null) finish("وجدت ${installed.label} لكنه لم يفتح. لم أفتح المتصفح.")
                        else handler.postDelayed({
                            val verified = SahabAccessibilityService.isPackageForeground(installed.packageName)
                            SahabDiagnostics.record(context, "APP_LAUNCH", verified)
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
                            if (!isCurrentTask(generation)) return@clickScreenElementVerified
                            SahabDiagnostics.record(context, "IN_APP_NAVIGATION", accepted && changed)
                            when {
                                !accepted -> finish("لم أجد عنصراً ظاهراً وفريداً باسم ${action.target}. لم أنقر على عنصر بديل.")
                                changed -> finish("انتقلت داخل التطبيق إلى ${action.target} وتغيرت الشاشة.")
                                else -> finish("قبل التطبيق النقر على ${action.target}، لكن لم أتحقق من تغير الشاشة.")
                            }
                        }
                    }
                }
                is SahabTaskAction.SearchCurrentApp -> {
                    searchHandler.executeCurrentAppSearch(
                        action.query,
                        generation,
                        adaptiveRetryBudget,
                        ::finish
                    )
                }
                is SahabTaskAction.SearchInApp -> {
                    searchHandler.executeInAppSearch(
                        action,
                        generation,
                        adaptiveRetryBudget,
                        ::finish
                    )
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
                        if (!VoiceTaskRetryPolicy.allowRetry(taskState, adaptiveRetryBudget)) {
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
                            if (!isCurrentTask(generation)) return@postDelayed
                            val actualText = SahabAccessibilityService.readFocusedFieldText()
                            val verified = VoiceTaskActionVerifier.typedTextMatches(
                                action.text,
                                actualText,
                                lastTypedPackage,
                                SahabAccessibilityService.currentPackage()
                            )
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
                    if (!VoiceTaskActionVerifier.canSendTypedMessage(
                            lastTypedText,
                            lastTypedPackage,
                            targetPackage,
                            focusedText
                        )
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
                            if (!isCurrentTask(generation)) return@postDelayed
                            val afterSignature = SahabAccessibilityService.currentScreenSignature()
                            val textAppeared = textToVerify.isNotBlank() &&
                                SahabAccessibilityService.screenContainsText(textToVerify)
                            val verified = VoiceTaskActionVerifier.messageSendVerified(
                                beforeSignature,
                                afterSignature,
                                textToVerify,
                                textAppeared
                            )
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

}
