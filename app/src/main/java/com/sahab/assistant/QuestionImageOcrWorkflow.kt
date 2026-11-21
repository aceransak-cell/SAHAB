package com.sahab.assistant

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import java.io.File

/**
 * Runs local OCR, verifies clipboard delivery, and prepares a user-reviewed
 * ChatGPT draft. OCR content is never submitted automatically.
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
            val copied = copyToClipboard(extracted)
            onStatus(
                if (copied) {
                    "استخرجت النص وتحققت من نسخه إلى الحافظة. أفتح ChatGPT كمسودة للمراجعة..."
                } else {
                    "استخرجت النص، لكن تعذر التحقق من نسخه إلى الحافظة. النص ظاهر داخل سحاب ويمكنك نسخه بعد المراجعة."
                }
            )
            QuestionImageChatHandoff(activity, handler, onStatus).send(extracted)
        }
    }

    private fun copyToClipboard(text: String): Boolean {
        if (text.isBlank() || text.length > MAX_CLIPBOARD_CHARS) return false
        return try {
            val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("SAHAB OCR", text))
            val stored = clipboard.primaryClip
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.coerceToText(activity)
                ?.toString()
            stored == text
        } catch (_: Exception) {
            false
        }
    }

    private companion object {
        const val MAX_CLIPBOARD_CHARS = 100_000
    }
}
