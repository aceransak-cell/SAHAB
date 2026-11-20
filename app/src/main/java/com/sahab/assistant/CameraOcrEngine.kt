package com.sahab.assistant

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object CameraOcrEngine {
    private val languages = listOf("ara", "eng", "rus")
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private const val MAX_MODEL_BYTES = 30L * 1024L * 1024L

    fun recognize(context: Context, imageFile: File, callback: (String) -> Unit) {
        val app = context.applicationContext
        executor.execute {
            val result = try {
                val root = File(app.filesDir, "tesseract")
                val tessdata = File(root, "tessdata")
                if (!tessdata.exists() && !tessdata.mkdirs()) error("تعذر إنشاء مجلد نماذج OCR")
                languages.forEach { language ->
                    val model = File(tessdata, "$language.traineddata")
                    if (!model.exists() || model.length() < 500_000L) downloadModel(language, model)
                }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(imageFile.absolutePath, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 2200 || bounds.outHeight / sample > 2200) sample *= 2
                val bitmap = BitmapFactory.decodeFile(
                    imageFile.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = sample }
                ) ?: error("تعذر فتح الصورة")
                val api = TessBaseAPI()
                try {
                    if (!api.init(root.absolutePath, languages.joinToString("+"))) error("تعذر تشغيل OCR متعدد اللغات")
                    api.setImage(bitmap)
                    api.getUTF8Text()?.trim().orEmpty().ifBlank { "لم أجد نصاً واضحاً في الصورة." }
                } finally {
                    api.recycle()
                    bitmap.recycle()
                }
            } catch (error: Exception) {
                "تعذر استخراج النص: ${error.message ?: "خطأ غير معروف"}"
            }
            main.post { callback(result) }
        }
    }

    private fun downloadModel(language: String, destination: File) {
        val url = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/$language.traineddata"
        val temporary = File(destination.parentFile, destination.name + ".download")
        if (temporary.exists()) temporary.delete()
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 30000
        connection.instanceFollowRedirects = true
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) error("تعذر تنزيل نموذج $language: HTTP ${connection.responseCode}")
            if (connection.contentLengthLong > MAX_MODEL_BYTES) error("نموذج OCR أكبر من الحد المسموح")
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
            if (total < 500_000L) error("نموذج OCR غير مكتمل")
            if (destination.exists()) destination.delete()
            if (!temporary.renameTo(destination)) error("تعذر حفظ نموذج OCR")
        } finally {
            connection.disconnect()
            if (temporary.exists()) temporary.delete()
        }
    }
}
