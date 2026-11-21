package com.sahab.assistant

import android.content.Context
import android.content.Intent
import android.os.Handler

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
                context.getSharedPreferences(SahabVoiceService.PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean(SahabVoiceService.KEY_QUESTION_CAPTURE_MODE, true).apply()
                val launch = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_CAPTURE_QUESTION_PAGE
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                val opened = SahabAccessibilityService.launchIntent(launch)
                if (opened) {
                    saveStatus("وضع تصوير الأسئلة نشط. التقط الصفحة، وسأرسل النص إلى ChatGPT. قل السؤال التالي لتصوير صفحة أخرى، أو إنهاء وضع الأسئلة للخروج.")
                } else {
                    try {
                        context.startActivity(launch)
                        saveStatus("وضع تصوير الأسئلة نشط. التقط الصفحة، وسأرسل النص إلى ChatGPT.")
                    } catch (_: Exception) {
                        saveStatus("تعذر فتح الكاميرا من الخلفية. افتح سحاب ثم أعد الأمر.")
                    }
                }
            }
            SahabCommand.ImportQuestionImage -> {
                val launch = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_PICK_QUESTION_IMAGE
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                val opened = SahabAccessibilityService.launchIntent(launch)
                if (opened) saveStatus("اختر الصورة التي التقطتها؛ سأستخرج النص محلياً ثم أرسله إلى ChatGPT.")
                else try {
                    context.startActivity(launch)
                    saveStatus("اختر الصورة التي التقطتها؛ سأستخرج النص محلياً ثم أرسله إلى ChatGPT.")
                } catch (_: Exception) {
                    saveStatus("تعذر فتح اختيار الصور. افتح سحاب وقل: انسخ النص.")
                }
            }
            SahabCommand.StopQuestionCapture -> {
                context.getSharedPreferences(SahabVoiceService.PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean(SahabVoiceService.KEY_QUESTION_CAPTURE_MODE, false).apply()
                saveStatus("أنهيت وضع تصوير الأسئلة.")
            }
            SahabCommand.OpenChatGPT -> {
                val ok = SahabAccessibilityService.launchApp("com.openai.chatgpt")
                saveStatus(if (ok) "طلبت فتح ChatGPT" else "تعذر فتح ChatGPT من الخلفية؛ افتحه يدوياً ثم تابع الأوامر.")
            }
            SahabCommand.ReturnToPreviousApp -> returnToPreviousApp()
            else -> return false
        }
        return true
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
