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
        if (!taskState.start(plan.actions.size)) return
        val generation = nextTaskGeneration()
        TaskCheckpointStore.begin(context, plan.actions.size, SahabAccessibilityService.currentPackage())
        val learningSkillId = SkillMemory.skillId(plan.actions)
        val now = System.currentTimeMillis()
        val priorOutcome = SkillMemory.outcomes(context).firstOrNull { it.skillId == learningSkillId }
            ?.takeIf { SkillLearningPolicy.isEvidenceFresh(it.updatedAt, now) }
        val adaptiveRetryBudget = SkillLearningPolicy.retryBudget(
            priorOutcome?.successes ?: 0,
            priorOutcome?.failures ?: 0
        )
        SahabDiagnostics.record(context, "TASK_STARTED")
        var lastTypedText = ""
        var lastTypedPackage = ""
        var fieldAttempts = 0
        val guardedActionSteps = mutableSetOf<Int>()
        saveStatus("فهمت المهمة. أنفذ خطواتها الآن.")

        fun finish(message: String, succeeded: Boolean? = null) {
            if (!isCurrentTask(generation)) return
            taskState.complete()
            TaskCheckpointStore.clear(context)
            // Only explicit verified outcomes train a skill. Cancellation,
            // ambiguity, missing permissions and unattempted steps are unknown,
            // not evidence that the underlying skill itself failed.
            if (succeeded != null) {
                SkillMemory.recordOutcome(context, learningSkillId, succeeded)
            }
            SahabDiagnostics.record(context, "TASK_FINISHED", succeeded)
            saveStatus(message)
        }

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
                    SahabDiagnostics.record(context, "TASK_DUPLICATE_ACTION_BLOCKED")
                    finish("تجاهلت تكرار خطوة من المهمة خلال لحظات قليلة لحماية التطبيق المفتوح.")
                    return
                }
            }
            taskState.checkpoint(index + 1)
            TaskCheckpointStore.update(context, index + 1, plan.actions.size, SahabAccessibilityService.currentPackage())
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
                    SahabDiagnostics.record(context, "CURRENT_APP_SEARCH")
                    searchCurrentApp(action.query, generation, adaptiveRetryBudget) { message, verified -> finish(message, verified) }
                }
                is SahabTaskAction.SearchInApp -> {
                    val matches = AppCatalog.findMatches(context, action.spokenName)
                    val installed = matches.singleOrNull()
                    val opened = if (installed == null) null else AppCatalog.launch(context, action.spokenName)
                    if (installed == null && matches.size > 1) {
                        finish("وجدت أكثر من تطبيق مطابق: ${matches.take(5).joinToString("، ") { it.label }}. اختر التطبيق من زر التطبيقات المثبتة ثم أعد أمر البحث.")
                    } else if (installed == null) {
                        finish("تطبيق ${action.spokenName} غير مثبت. لم أستخدم المتصفح.")
                    } else if (opened == null) {
                        finish("وجدت ${installed.label} لكنه تعذر تشغيله. لم أستخدم المتصفح.")
                    } else {
                        saveStatus("أرسلت طلب فتح ${opened.label}. أتحقق من ظهور التطبيق...")
                        fun retrySearch(attempt: Int) {
                            if (!isCurrentTask(generation)) return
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
                                if (VoiceTaskRetryPolicy.allowRetry(taskState, adaptiveRetryBudget)) {
                                    taskState.waiting()
                                    saveStatus("أنتظر ظهور ${opened.label} في المقدمة قبل التفاعل معه...")
                                    handler.postDelayed({ retrySearch(attempt + 1) }, 650L)
                                } else {
                                    finish("لم أتحقق من ظهور ${opened.label} في المقدمة؛ أوقفت البحث لحماية التطبيق المفتوح.")
                                }
                                return
                            }
                            fun typeAndSubmit(alreadyTyped: Boolean = false) {
                                if (!isCurrentTask(generation)) return
                                val typed = alreadyTyped || SahabAccessibilityService.typeSearchText(action.query)
                                if (!typed) {
                                    if (!VoiceTaskRetryPolicy.allowRetry(taskState, adaptiveRetryBudget)) {
                                        finish("بلغت المهمة حد إعادة المحاولة الآمن.")
                                        return
                                    }
                                    taskState.waiting()
                                    handler.postDelayed({ retrySearch(attempt + 1) }, 500L)
                                    return
                                }
                                saveStatus("كتبت عبارة البحث داخل ${opened.label}. أبحث عن زر تنفيذ البحث...")
                                handler.postDelayed({
                                    if (!isCurrentTask(generation)) return@postDelayed
                                    val submitted = SahabAccessibilityService.submitSearch()
                                    SahabDiagnostics.record(context, "IN_APP_SEARCH", submitted)
                                    val visibleResults = if (submitted) SahabAccessibilityService.readInteractiveResults() else emptyList()
                                    val verified = VoiceTaskActionVerifier.searchResultsVerified(submitted, visibleResults.size)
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
                            } else if (VoiceTaskRetryPolicy.allowRetry(taskState, adaptiveRetryBudget)) {
                                taskState.waiting()
                                handler.postDelayed({ retrySearch(attempt + 1) }, 650L)
                            } else {
                                finish("بلغت المهمة حد إعادة المحاولة الآمن.")
                            }
                        }
                        handler.postDelayed({
                            if (!isCurrentTask(generation)) return@postDelayed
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
