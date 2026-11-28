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
    private val LANGUAGES = listOf("ara", "eng", "rus")
    private const val MAX_MODEL_BYTES = 30L * 1024L * 1024L
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun recognize(context: Context, bitmap: Bitmap, callback: (String) -> Unit) {
        recognizeDetailed(context, bitmap) { result -> callback(result.text) }
    }

    fun recognizeDetailed(context: Context, bitmap: Bitmap, callback: (OcrResult) -> Unit) {
        val appContext = context.applicationContext
        executor.execute {
            val imageWidth = bitmap.width
            val imageHeight = bitmap.height
            val result = try {
                val dataDirectory = File(appContext.filesDir, "tesseract")
                val tessDataDirectory = File(dataDirectory, "tessdata")
                if (!tessDataDirectory.exists() && !tessDataDirectory.mkdirs()) {
                    error("تعذر إنشاء مجلد بيانات OCR")
                }
                LANGUAGES.forEach { language ->
                    val model = File(tessDataDirectory, "$language.traineddata")
                    if (!model.exists() || model.length() < 1_000_000L) {
                        downloadLanguageModel(language, model)
                    }
                }
                val tess = TessBaseAPI()
                try {
                    if (!tess.init(dataDirectory.absolutePath, LANGUAGES.joinToString("+"))) {
                        error("تعذر تهيئة محرك OCR العربي والإنجليزي")
                    }
                    tess.setImage(bitmap)
                    val recognizedText = normalizeDigits(tess.getUTF8Text()?.trim().orEmpty())
                    val words = readWordGeometry(tess)
                    OcrResult(
                        text = recognizedText,
                        words = words,
                        meanConfidence = tess.meanConfidence().coerceIn(0, 100),
                        imageWidth = imageWidth,
                        imageHeight = imageHeight
                    )
                } finally {
                    tess.recycle()
                }
            } catch (error: Exception) {
                val message = "تعذر تحليل الصورة بالنص العربي: ${error.message ?: "خطأ غير معروف"}"
                OcrResult(message, emptyList(), 0, message)
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
            mainHandler.post { callback(result) }
        }
    }

    private fun readWordGeometry(tess: TessBaseAPI): List<OcrWord> {
        val iterator = tess.resultIterator ?: return emptyList()
        val output = ArrayList<OcrWord>()
        val level = TessBaseAPI.PageIteratorLevel.RIL_WORD
        try {
            iterator.begin()
            do {
                val text = normalizeDigits(iterator.getUTF8Text(level)?.trim().orEmpty())
                val bounds = iterator.getBoundingRect(level)
                val confidence = iterator.confidence(level).coerceIn(0f, 100f)
                if (text.isNotBlank() && bounds.width() > 0 && bounds.height() > 0) {
                    output.add(
                        OcrWord(
                            text = text,
                            bounds = OcrBounds(bounds.left, bounds.top, bounds.right, bounds.bottom),
                            confidence = confidence
                        )
                    )
                }
            } while (iterator.next(level) && output.size < OcrResult.MAX_WORDS)
        } finally {
            iterator.delete()
        }
        return output
    }

    private fun normalizeDigits(value: String): String = value.map { character ->
        when (character) {
            in '٠'..'٩' -> ('0'.code + (character.code - '٠'.code)).toChar()
            in '۰'..'۹' -> ('0'.code + (character.code - '۰'.code)).toChar()
            else -> character
        }
    }.joinToString("")

    private fun downloadLanguageModel(language: String, destination: File) {
        val modelUrl = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/$language.traineddata"
        val temporary = File(destination.parentFile, destination.name + ".download")
        if (temporary.exists()) temporary.delete()
        val connection = (URL(modelUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            requestMethod = "GET"
            instanceFollowRedirects = true
        }
        try {
            connection.connect()
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                error("تعذر تنزيل نموذج OCR للغة $language: HTTP ${connection.responseCode}")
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
            if (total < 1_000_000L) error("ملف نموذج OCR للغة $language غير مكتمل")
            if (destination.exists()) destination.delete()
            if (!temporary.renameTo(destination)) error("تعذر حفظ نموذج OCR على الهاتف")
        } finally {
            connection.disconnect()
            if (temporary.exists()) temporary.delete()
        }
    }
}
