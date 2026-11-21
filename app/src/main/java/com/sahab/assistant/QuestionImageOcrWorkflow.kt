package com.sahab.assistant

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Handler
import java.io.File

/**
 * Runs local OCR, presents extracted text through callbacks, and prepares a
 * user-reviewed ChatGPT draft. OCR content is never submitted automatically.
 */
internal class QuestionImageOcrWorkflow(
    private val activity: Activity,
    private val handler: Handler,
    private val onStatus: (String) -> Unit,
    private val onTranscript: (String) -> Unit
) {

    fun process(image: File) {
        onStatus("أحلل الصورة محلياً بالعربية والإنجليزية والروسية...")
        CameraOcrEngine.recognize(activity, image) { extracted ->
            if (activity.isFinishing || activity.isDestroyed) {
                image.delete()
                return@recognize
            }
            image.delete()

            if (extracted.isBlank() ||
                extracted.startsWith("تعذر استخراج النص:") ||
                extracted == "لم أجد نصاً واضحاً في الصورة."
            ) {
                val message = extracted.ifBlank { "لم أجد نصاً واضحاً في الصورة." }
                onStatus(message)
                onTranscript(message)
                return@recognize
            }

            onTranscript("النص المستخرج محلياً:\n\n$extracted")
            copyToClipboard(extracted)
            onStatus("استخرجت النص ونسخته إلى الحافظة محلياً. أفتح ChatGPT...")
            QuestionImageChatHandoff(activity, handler, onStatus).send(extracted)
        }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = activity.getSystemService(Activity.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("SAHAB OCR", text))
    }
}
