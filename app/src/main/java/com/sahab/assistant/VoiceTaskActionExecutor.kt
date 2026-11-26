package com.sahab.assistant

import android.content.Context
import android.os.Handler

/**
 * Executes the direct app, screen-target, and external-page actions in a task.
 * Search and text actions are delegated to their specialized handlers.
 */
internal class VoiceTaskActionExecutor(
    private val context: Context,
    private val handler: Handler,
    private val taskState: TaskExecutionState,
    private val isCurrentTask: (Long) -> Boolean,
    private val saveStatus: (String) -> Unit,
    private val openWebUrl: (String) -> Boolean
) {
    fun execute(
        action: SahabTaskAction,
        index: Int,
        totalSteps: Int,
        generation: Long,
        runStep: (Int) -> Unit,
        finishTask: (String, Boolean?) -> Unit
    ): Boolean {
        if (taskState.expectedPackage().isNullOrBlank() &&
            action !is SahabTaskAction.OpenChatGPT &&
            action !is SahabTaskAction.OpenInstalledApp &&
            action !is SahabTaskAction.OpenUrl
        ) {
            SahabAccessibilityService.currentPackage()?.let(taskState::bindExpectedPackage)
        }
        fun finish(message: String, succeeded: Boolean? = null) {
            finishTask(message, succeeded)
        }

        when (action) {
            SahabTaskAction.OpenChatGPT -> {
                val chatGptPackage = "com.openai.chatgpt"
                taskState.bindExpectedPackage(chatGptPackage)
                if (!ForegroundAppLaunchPolicy.shouldLaunch(
                        SahabAccessibilityService.isPackageForeground(chatGptPackage)
                    )
                ) {
                    saveStatus("تطبيق ChatGPT مفتوح بالفعل في المقدمة؛ سأتابع دون إعادة تشغيله.")
                    if (index + 1 < totalSteps) {
                        if (!handler.post {
                                if (isCurrentTask(generation)) runStep(index + 1)
                            }
                        ) {
                            finish("تعذر جدولة متابعة المهمة بعد التأكد من أن التطبيق مفتوح.", null)
                        }
                    } else {
                        finish("تطبيق ChatGPT مفتوح بالفعل في المقدمة.", true)
                    }
                } else {
                    val matches = AppCatalog.findMatches(context, "شات جي بي تي")
                    val installed = matches.singleOrNull()
                    val opened = if (installed == null) null else AppCatalog.launch(context, "شات جي بي تي")
                    if (installed == null && matches.size > 1) {
                        finish("وجدت أكثر من نسخة من ChatGPT. اختر النسخة المطلوبة من زر التطبيقات المثبتة ثم أعد الأمر.")
                    } else if (opened != null) {
                        saveStatus("أرسلت طلب فتح ChatGPT. أتحقق من ظهوره...")
                        val verificationScheduled = handler.postDelayed({
                            if (!isCurrentTask(generation)) return@postDelayed
                            val foreground = SahabAccessibilityService.isPackageForeground(opened.packageName)
                            val verification = VoiceTaskActionVerifier.classify(
                                actionAccepted = true,
                                postconditionVerified = if (foreground) true else null,
                                evidenceFresh = true,
                                evidenceSource = ActionEvidenceSource.FOREGROUND_PACKAGE,
                                reasonCode = if (foreground) "CHATGPT_FOREGROUND" else "CHATGPT_FOREGROUND_NOT_CONFIRMED",
                                action = UniversalInteractionAction.OPEN_APP
                            )
                            SahabDiagnostics.record(context, "CHATGPT_LAUNCH", verification.isVerifiedSuccess)
                            if (verification.isVerifiedSuccess) {
                                saveStatus("ظهر تطبيق ChatGPT. أنتظر خانة الرسالة...")
                                runStep(index + 1)
                            } else {
                                finish("تم العثور على ChatGPT، لكن لم أتحقق من ظهوره في المقدمة. لم أكتب أو أرسل شيئاً.", false)
                            }
                        }, 1300L)
                        if (!verificationScheduled) {
                            finish("أرسلت طلب فتح ChatGPT، لكن تعذر جدولة التحقق من ظهوره. أوقفت المهمة دون الكتابة أو الإرسال.", null)
                        }
                    } else {
                        finish("لم أجد تطبيق ChatGPT مثبتاً أو تعذر تشغيله. لم أفتح المتصفح تلقائياً.")
                    }
                }
            }
            is SahabTaskAction.OpenInstalledApp -> {
                val matches = AppCatalog.findMatches(context, action.spokenName)
                val installed = matches.singleOrNull()
                if (installed == null && matches.size > 1) {
                    finish("وجدت أكثر من تطبيق مطابق: ${matches.take(5).joinToString("، ") { it.label }}. استخدم زر التطبيقات المثبتة واختر التطبيق المقصود.")
                } else if (installed == null) {
                    finish("لم أجد تطبيقاً مثبتاً باسم ${action.spokenName}. لم أفتح المتصفح.")
                } else if (!ForegroundAppLaunchPolicy.shouldLaunch(
                        SahabAccessibilityService.isPackageForeground(installed.packageName)
                    )
                ) {
                    taskState.bindExpectedPackage(installed.packageName)
                    saveStatus("تطبيق ${installed.label} مفتوح بالفعل في المقدمة؛ لن أعيد تشغيله.")
                    if (index + 1 < totalSteps) {
                        if (!handler.post {
                                if (isCurrentTask(generation)) runStep(index + 1)
                            }
                        ) {
                            finish("تعذر جدولة متابعة المهمة بعد التأكد من أن التطبيق مفتوح.", null)
                        }
                    } else {
                        finish("تطبيق ${installed.label} مفتوح بالفعل في المقدمة.", true)
                    }
                } else {
                    val opened = AppCatalog.launch(context, action.spokenName)
                    if (opened == null) finish("وجدت ${installed.label} لكنه لم يفتح. لم أفتح المتصفح.")
                    else {
                        val verificationScheduled = handler.postDelayed({
                        if (!isCurrentTask(generation)) return@postDelayed
                        val foreground = SahabAccessibilityService.isPackageForeground(installed.packageName)
                        val verification = VoiceTaskActionVerifier.classify(
                            actionAccepted = true,
                            postconditionVerified = if (foreground) true else null,
                            evidenceFresh = true,
                            evidenceSource = ActionEvidenceSource.FOREGROUND_PACKAGE,
                            reasonCode = if (foreground) "APP_FOREGROUND" else "APP_FOREGROUND_NOT_CONFIRMED",
                            action = UniversalInteractionAction.OPEN_APP
                        )
                        SahabDiagnostics.record(context, "APP_LAUNCH", verification.isVerifiedSuccess)
                        if (verification.isVerifiedSuccess) taskState.bindExpectedPackage(installed.packageName)
                        if (verification.isVerifiedSuccess && index + 1 < totalSteps) {
                            saveStatus("ظهر تطبيق ${installed.label}. أنتقل الآن إلى العنصر المطلوب...")
                            runStep(index + 1)
                        } else {
                            finish(
                                if (verification.isVerifiedSuccess) "فتحت تطبيق ${installed.label} وتأكدت من ظهوره."
                                else "أرسلت طلب فتح ${installed.label}، لكن لم أتحقق من ظهوره في المقدمة.",
                                when (verification.outcome) {
                                    ActionOutcome.VERIFIED_SUCCESS -> true
                                    ActionOutcome.VERIFIED_FAILURE -> false
                                    ActionOutcome.AMBIGUOUS, ActionOutcome.NOT_APPLICABLE -> null
                                }
                            )
                        }
                        }, 1100L)
                        if (!verificationScheduled) {
                            finish("أرسلت طلب فتح ${installed.label}، لكن تعذر جدولة التحقق من ظهوره. أوقفت المهمة.", null)
                        }
                    }
                }
            }
            is SahabTaskAction.ClickScreenElement -> {
                val intendedPackage = taskState.expectedPackage()
                val currentPackage = SahabAccessibilityService.currentPackage().orEmpty()
                if (!SahabAccessibilityService.isEnabled()) {
                    finish("خدمة إمكانية الوصول غير مفعلة؛ لا أستطيع التنقل داخل التطبيق بأمان.")
                } else if (intendedPackage.isNullOrBlank() || currentPackage != intendedPackage ||
                    !SahabAccessibilityService.isPackageForeground(intendedPackage)
                ) {
                    finish("تغير التطبيق أو الشاشة عن هدف المهمة؛ أوقفت النقر دون نقل الأمر إلى نافذة أخرى.", false)
                } else {
                    saveStatus("أبحث عن العنصر الظاهر: ${action.target}...")
                    SahabAccessibilityService.clickScreenElementWhenAvailableVerifiedResult(
                        target = action.target,
                        expectedPackage = intendedPackage
                    ) { verification ->
                        if (!isCurrentTask(generation)) return@clickScreenElementWhenAvailableVerifiedResult
                        SahabDiagnostics.record(context, "IN_APP_NAVIGATION", verification.isVerifiedSuccess)
                        when (verification.outcome) {
                            ActionOutcome.VERIFIED_FAILURE ->
                                finish("لم يظهر عنصر فريد باسم ${action.target} ضمن مهلة الانتظار، أو تغيّر التطبيق المستهدف. لم أنقر على عنصر بديل.", false)
                            ActionOutcome.VERIFIED_SUCCESS -> {
                                if (index + 1 < totalSteps) {
                                    saveStatus("انتقلت داخل التطبيق إلى ${action.target}. أتابع الخطوة التالية...")
                                    runStep(index + 1)
                                } else {
                                    finish("انتقلت داخل التطبيق إلى ${action.target} وتغيرت الشاشة.", true)
                                }
                            }
                            ActionOutcome.AMBIGUOUS ->
                                finish("قبل التطبيق النقر على ${action.target}، لكن لم أتحقق من تغير الشاشة.")
                            ActionOutcome.NOT_APPLICABLE ->
                                finish("تعذر تحديد نتيجة النقر على ${action.target}.")
                        }
                    }
                }
            }
            is SahabTaskAction.OpenUrl -> {
                val beforeUrl = SahabAccessibilityService.currentWebUrl()
                val beforeScreenSignature = SahabAccessibilityService.currentScreenSignature()
                val openAccepted = openWebUrl(action.url)
                if (openAccepted) {
                    val verificationScheduled = handler.postDelayed({
                    if (!isCurrentTask(generation)) return@postDelayed
                    val afterUrl = SahabAccessibilityService.currentWebUrl()
                    val afterScreenSignature = SahabAccessibilityService.currentScreenSignature()
                    val externalWindow = SahabAccessibilityService.hasExternalWindow()
                    val navigationVerified = VoiceTaskActionVerifier.webNavigationVerified(
                        openAccepted = true,
                        externalWindowVisible = externalWindow,
                        beforeUrl = beforeUrl,
                        afterUrl = afterUrl,
                        requestedUrl = action.url,
                        beforeScreenSignature = beforeScreenSignature,
                        afterScreenSignature = afterScreenSignature
                    )
                    val verification = VoiceTaskActionVerifier.classify(
                        actionAccepted = true,
                        postconditionVerified = if (navigationVerified) true else null,
                        evidenceFresh = !afterUrl.isNullOrBlank(),
                        evidenceSource = ActionEvidenceSource.WEB_URL,
                        reasonCode = if (navigationVerified) "WEB_URL_VISIBLE_AFTER_OPEN" else "WEB_URL_NOT_CONFIRMED",
                        action = UniversalInteractionAction.OPEN_URL
                    )
                    if (verification.isVerifiedSuccess) {
                        SahabAccessibilityService.currentPackage()?.let(taskState::bindExpectedPackage)
                    }
                    if (verification.isVerifiedSuccess && index + 1 < totalSteps) {
                        saveStatus("فتحت ${action.label} وتحققت من عنوان الصفحة في المتصفح. أتابع الخطوة التالية...")
                        runStep(index + 1)
                    } else {
                        finish(
                            if (verification.isVerifiedSuccess) "فتحت ${action.label} وتحققت من عنوان الصفحة."
                            else "أرسلت طلب فتح ${action.label}، لكن لم أتحقق من عنوان الصفحة. لم أعتبر مجرد ظهور نافذة خارجية دليلاً على النجاح.",
                            when (verification.outcome) {
                                ActionOutcome.VERIFIED_SUCCESS -> true
                                ActionOutcome.VERIFIED_FAILURE -> false
                                ActionOutcome.AMBIGUOUS, ActionOutcome.NOT_APPLICABLE -> null
                            }
                        )
                    }
                    }, 1300L)
                    if (!verificationScheduled) {
                        finish("أرسلت طلب فتح ${action.label}، لكن تعذر جدولة التحقق من عنوان الصفحة. أوقفت المهمة دون متابعة خطوات تعتمد عليه.", null)
                    }
                } else finish("تعذر فتح ${action.label}. تأكد من وجود متصفح.")
            }
            else -> return false
        }
        return true
    }
}
