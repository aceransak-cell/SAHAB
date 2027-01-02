package com.sahab.assistant

import android.app.Activity
import android.os.Handler

/**
 * Transfers locally extracted question text to ChatGPT as an editable draft.
 * It deliberately never submits private OCR content automatically.
 */
internal class QuestionImageChatHandoff(
    private val activity: Activity,
    private val handler: Handler,
    private val onStatus: (String) -> Unit
) {

    fun send(extracted: String) {
        if (extracted.isBlank() || activity.isFinishing || activity.isDestroyed) return

        val prompt = """
            Пожалуйста, реши это задание и объясни ответ простыми словами на русском языке.
            Дай краткое решение по шагам. Сначала напиши готовый ответ, затем коротко объясни ход решения.
            Если текст содержит несколько вопросов, пронумеруй ответы.

            Текст задания:
            $extracted
        """.trimIndent()

        if (!SahabAccessibilityService.launchApp(CHATGPT_PACKAGE)) {
            val launchIntent = activity.packageManager.getLaunchIntentForPackage(CHATGPT_PACKAGE)
            if (launchIntent == null) {
                onStatus("لم أجد تطبيق ChatGPT مثبتاً. احتفظت بالنص المستخرج داخل سحاب.")
                return
            }
            try {
                activity.startActivity(launchIntent)
            } catch (error: Exception) {
                onStatus("تعذر فتح ChatGPT: ${error.message ?: "خطأ غير معروف"}")
                return
            }
        }
        waitForChatGptAndDraft(prompt)
    }

    private fun waitForChatGptAndDraft(prompt: String) {
        var attempts = 0
        val maxAttempts = 12
        val runnable = object : Runnable {
            override fun run() {
                if (activity.isFinishing || activity.isDestroyed) return
                attempts++
                if (!SahabAccessibilityService.isPackageForeground(CHATGPT_PACKAGE)) {
                    if (attempts < maxAttempts) {
                        handler.postDelayed(this, 700L)
                    } else {
                        onStatus("فتحت ChatGPT لكن لم أتحقق من ظهوره. النص المستخرج ما زال محفوظاً داخل سحاب.")
                    }
                    return
                }
                if (!SahabAccessibilityService.typeIntoMessageField(prompt, CHATGPT_PACKAGE)) {
                    if (attempts < maxAttempts) {
                        handler.postDelayed(this, 700L)
                    } else {
                        onStatus("ظهر ChatGPT لكن لم أتعرف على خانة الرسالة. لم أكتب أو أرسل النص.")
                    }
                    return
                }
                onStatus("أدخلت النص المستخرج في ChatGPT كمسودة. راجعه ثم اضغط إرسال بنفسك.")
            }
        }
        handler.postDelayed(runnable, 1100L)
    }

    private companion object {
        const val CHATGPT_PACKAGE = "com.openai.chatgpt"
    }
}
