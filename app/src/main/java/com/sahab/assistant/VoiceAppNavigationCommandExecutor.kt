package com.sahab.assistant

import android.content.Context
import android.content.Intent
import android.os.Handler

/**
 * Avoids redundant launcher requests when the requested app is already active.
 * Background tasks are intentionally not treated as foreground: UI interaction
 * requires bringing that existing task to the front.
 */
internal object ForegroundAppLaunchPolicy {
    fun shouldLaunch(isTargetForeground: Boolean): Boolean = !isTargetForeground
}

/**
 * Executes commands that launch apps or hand off to external app workflows.
 */
internal class VoiceAppNavigationCommandExecutor(
    private val context: Context,
    private val handler: Handler,
    private val saveStatus: (String) -> Unit
) {
    fun execute(command: SahabCommand): Boolean {
        when (command) {
            SahabCommand.StartQuestionCapture -> {
                val launch = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_CAPTURE_QUESTION_PAGE
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                if (launchMainActivity(launch)) {
                    context.getSharedPreferences(SahabVoiceService.PREFS, Context.MODE_PRIVATE).edit()
                        .putBoolean(SahabVoiceService.KEY_QUESTION_CAPTURE_MODE, true).apply()
                    verifyForegroundLaunch(
                        action = "QUESTION_CAPTURE_LAUNCH",
                        expectedPackage = context.packageName,
                        successMessage = "وضع تصوير الأسئلة نشط. التقط الصفحة، وسأرسل النص إلى ChatGPT. قل السؤال التالي لتصوير صفحة أخرى، أو إنهاء وضع الأسئلة للخروج.",
                        ambiguousMessage = "أرسلت طلب فتح وضع تصوير الأسئلة، لكن لم أتحقق من ظهور شاشة سحاب. لم أبدأ أي إجراء آخر.",
                        onUnverified = {
                            context.getSharedPreferences(SahabVoiceService.PREFS, Context.MODE_PRIVATE).edit()
                                .putBoolean(SahabVoiceService.KEY_QUESTION_CAPTURE_MODE, false).apply()
                        }
                    )
                } else {
                    context.getSharedPreferences(SahabVoiceService.PREFS, Context.MODE_PRIVATE).edit()
                        .putBoolean(SahabVoiceService.KEY_QUESTION_CAPTURE_MODE, false).apply()
                    saveStatus("تعذر فتح الكاميرا من الخلفية. افتح سحاب ثم أعد الأمر.")
                }
            }
            SahabCommand.ImportQuestionImage -> {
                val launch = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_PICK_QUESTION_IMAGE
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                if (launchMainActivity(launch)) {
                    verifyForegroundLaunch(
                        action = "QUESTION_IMAGE_IMPORT_LAUNCH",
                        expectedPackage = context.packageName,
                        successMessage = "اختر الصورة التي التقطتها؛ سأستخرج النص محلياً ثم أرسله إلى ChatGPT.",
                        ambiguousMessage = "أرسلت طلب فتح اختيار الصور، لكن لم أتحقق من ظهور شاشة سحاب. افتح شاشة الاختيار يدوياً قبل المتابعة."
                    )
                } else {
                    saveStatus("تعذر فتح اختيار الصور. افتح سحاب وقل: انسخ النص.")
                }
            }
            SahabCommand.StopQuestionCapture -> {
                context.getSharedPreferences(SahabVoiceService.PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean(SahabVoiceService.KEY_QUESTION_CAPTURE_MODE, false).apply()
                saveStatus("أنهيت وضع تصوير الأسئلة.")
            }
            SahabCommand.OpenChatGPT -> {
                val packageName = "com.openai.chatgpt"
                if (!ForegroundAppLaunchPolicy.shouldLaunch(
                        SahabAccessibilityService.isPackageForeground(packageName)
                    )
                ) {
                    saveStatus("تطبيق ChatGPT مفتوح بالفعل في المقدمة؛ لن أعيد فتحه.")
                } else {
                    val accepted = SahabAccessibilityService.launchApp(packageName)
                    if (accepted) {
                        verifyForegroundLaunch(
                            action = "OPEN_CHATGPT",
                            expectedPackage = packageName,
                            successMessage = "ظهر تطبيق ChatGPT في المقدمة.",
                            ambiguousMessage = "أرسلت طلب فتح ChatGPT، لكن لم أتحقق من ظهوره في المقدمة. افتحه يدوياً قبل متابعة الأوامر."
                        )
                    } else {
                        SahabDiagnostics.record(context, "OPEN_CHATGPT", false)
                        saveStatus("تعذر فتح ChatGPT من الخلفية؛ افتحه يدوياً ثم تابع الأوامر.")
                    }
                }
            }
            SahabCommand.ReturnToPreviousApp -> returnToPreviousApp()
            else -> return false
        }
        return true
    }

    private fun launchMainActivity(intent: Intent): Boolean {
        if (SahabAccessibilityService.launchIntent(intent)) return true
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun verifyForegroundLaunch(
        action: String,
        expectedPackage: String,
        successMessage: String,
        ambiguousMessage: String,
        onUnverified: () -> Unit = {}
    ) {
        saveStatus("أرسلت طلب فتح الشاشة المطلوبة. أتحقق من ظهورها...")
        val verificationScheduled = handler.postDelayed({
            val foreground = SahabAccessibilityService.isPackageForeground(expectedPackage)
            val verification = VoiceTaskActionVerifier.classify(
                actionAccepted = true,
                postconditionVerified = if (foreground) true else null,
                evidenceFresh = true,
                evidenceSource = ActionEvidenceSource.FOREGROUND_PACKAGE,
                reasonCode = if (foreground) "${action}_FOREGROUND" else "${action}_FOREGROUND_NOT_CONFIRMED",
                action = UniversalInteractionAction.OPEN_APP
            )
            SahabDiagnostics.record(context, action, verification.isVerifiedSuccess)
            if (!verification.isVerifiedSuccess) onUnverified()
            saveStatus(if (verification.isVerifiedSuccess) successMessage else ambiguousMessage)
        }, 1000L)
        if (!verificationScheduled) {
            onUnverified()
            saveStatus(ambiguousMessage)
        }
    }

    private fun returnToPreviousApp() {
        val previousPackage = SahabAccessibilityService.previousAppPackage()
        if (previousPackage.isNullOrBlank()) {
            saveStatus("لا يوجد تطبيق سابق حديث يمكن الرجوع إليه.")
            return
        }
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
                    val verificationScheduled = handler.postDelayed({
                        val foreground = SahabAccessibilityService.isPackageForeground(opened.packageName)
                        val verification = VoiceTaskActionVerifier.classify(
                            actionAccepted = true,
                            postconditionVerified = if (foreground) true else null,
                            evidenceFresh = true,
                            evidenceSource = ActionEvidenceSource.FOREGROUND_PACKAGE,
                            reasonCode = if (foreground) "RETURN_PREVIOUS_APP_FOREGROUND" else "RETURN_PREVIOUS_APP_FOREGROUND_NOT_CONFIRMED",
                            action = UniversalInteractionAction.OPEN_APP
                        )
                        SahabDiagnostics.record(context, "RETURN_PREVIOUS_APP", verification.isVerifiedSuccess)
                        saveStatus(if (verification.isVerifiedSuccess) {
                            "ظهر التطبيق السابق في المقدمة: " + opened.label + "."
                        } else {
                            "أرسلت طلب العودة إلى التطبيق السابق، لكن لم أتحقق من ظهوره. لم أفتح تطبيقاً بديلاً."
                        })
                    }, 1000L)
                    if (!verificationScheduled) {
                        saveStatus("طلبت العودة إلى التطبيق السابق، لكن تعذر جدولة التحقق من ظهوره. لم أفتح تطبيقاً بديلاً.")
                    }
                }
            }
        }
    }
}
