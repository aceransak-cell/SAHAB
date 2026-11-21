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
        fun finish(message: String, succeeded: Boolean? = null) {
            finishTask(message, succeeded)
        }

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
                        if (verified && index + 1 < totalSteps) {
                            saveStatus("ظهر تطبيق ${installed.label}. أنتقل الآن إلى العنصر المطلوب...")
                            runStep(index + 1)
                        } else {
                            finish(
                                if (verified) "فتحت تطبيق ${installed.label} وتأكدت من ظهوره."
                                else "أرسلت طلب فتح ${installed.label}، لكن لم أتحقق من ظهوره في المقدمة.",
                                verified
                            )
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
                            changed && index + 1 < totalSteps -> {
                                saveStatus("انتقلت داخل التطبيق إلى ${action.target}. أتابع الخطوة التالية...")
                                runStep(index + 1)
                            }
                            changed -> finish("انتقلت داخل التطبيق إلى ${action.target} وتغيرت الشاشة.", true)
                            else -> finish("قبل التطبيق النقر على ${action.target}، لكن لم أتحقق من تغير الشاشة.")
                        }
                    }
                }
            }
            is SahabTaskAction.OpenUrl -> {
                if (openWebUrl(action.url)) handler.postDelayed({
                    if (!isCurrentTask(generation)) return@postDelayed
                    val verified = SahabAccessibilityService.hasExternalWindow()
                    if (verified && index + 1 < totalSteps) {
                        saveStatus("فتحت ${action.label} وتأكدت من ظهور الصفحة. أتابع الخطوة التالية...")
                        runStep(index + 1)
                    } else {
                        finish(
                            if (verified) "فتحت ${action.label} وظهرت شاشة خارج سحاب."
                            else "أرسلت طلب فتح ${action.label} لكن لم أتحقق من ظهور الصفحة.",
                            verified
                        )
                    }
                }, 1300L) else finish("تعذر فتح ${action.label}. تأكد من وجود متصفح.")
            }
            else -> return false
        }
        return true
    }
}
