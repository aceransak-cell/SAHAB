package com.sahab.assistant

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object ArabicOcrEngine {
    private const val MODEL_URL =
        "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/ara.traineddata"
    private const val MAX_MODEL_BYTES = 30L * 1024L * 1024L
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun recognize(context: Context, bitmap: Bitmap, callback: (String) -> Unit) {
        val appContext = context.applicationContext
        executor.execute {
            val result = try {
                val dataDirectory = File(appContext.filesDir, "tesseract")
                val tessDataDirectory = File(dataDirectory, "tessdata")
                if (!tessDataDirectory.exists() && !tessDataDirectory.mkdirs()) {
                    error("تعذر إنشاء مجلد بيانات OCR")
                }
                val model = File(tessDataDirectory, "ara.traineddata")
                if (!model.exists() || model.length() < 1_000_000L) {
                    downloadArabicModel(model)
                }
                val tess = TessBaseAPI()
                try {
                    if (!tess.init(dataDirectory.absolutePath, "ara")) {
                        error("تعذر تهيئة محرك OCR العربي")
                    }
                    tess.setImage(bitmap)
                    normalizeDigits(tess.getUTF8Text()?.trim().orEmpty())
                } finally {
                    tess.recycle()
                }
            } catch (error: Exception) {
                "تعذر تحليل الصورة بالنص العربي: ${error.message ?: "خطأ غير معروف"}"
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
            mainHandler.post { callback(result) }
        }
    }

    private fun normalizeDigits(value: String): String = value.map { character ->
        when (character) {
            in '٠'..'٩' -> ('0'.code + (character.code - '٠'.code)).toChar()
            in '۰'..'۹' -> ('0'.code + (character.code - '۰'.code)).toChar()
            else -> character
        }
    }.joinToString("")

    private fun downloadArabicModel(destination: File) {
        val temporary = File(destination.parentFile, destination.name + ".download")
        if (temporary.exists()) temporary.delete()
        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            requestMethod = "GET"
            instanceFollowRedirects = true
        }
        try {
            connection.connect()
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                error("تعذر تنزيل نموذج اللغة العربية: HTTP ${connection.responseCode}")
            }
            val declaredLength = connection.contentLengthLong
            if (declaredLength > MAX_MODEL_BYTES) error("حجم نموذج OCR أكبر من الحد المسموح")
            var total = 0L
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_MODEL_BYTES) error("تجاوز تنزيل نموذج OCR الحد المسموح")
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (total < 1_000_000L) error("ملف نموذج OCR غير مكتمل")
            if (destination.exists()) destination.delete()
            if (!temporary.renameTo(destination)) error("تعذر حفظ نموذج OCR على الهاتف")
        } finally {
            connection.disconnect()
            if (temporary.exists()) temporary.delete()
        }
    }
}
