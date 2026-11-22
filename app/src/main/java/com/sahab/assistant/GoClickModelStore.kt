package com.sahab.assistant

import android.content.Context
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

internal data class GoClickModelFiles(
    val directory: File,
    val visionEncoder: File,
    val textEncoder: File,
    val decoder: File
)

internal data class GoClickDownloadProgress(
    val fileName: String,
    val downloadedBytes: Long,
    val expectedBytes: Long?,
    val completedFiles: Int,
    val totalFiles: Int
)

/**
 * Downloads the MIT-licensed GoClick INT8 model only when visual grounding is first
 * requested. Model files remain in app-private storage and are reused offline.
 *
 * The three ONNX weights total approximately 303 MB. They are deliberately not
 * bundled into the APK, avoiding a very large base installation.
 */
internal object GoClickModelStore {
    private const val REPOSITORY =
        "https://huggingface.co/ThreeLucky/Goclick-Ondevice/resolve/main/"
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 45_000
    private const val BUFFER_SIZE = 256 * 1024

    private data class ModelAsset(
        val name: String,
        val minimumBytes: Long,
        val maximumBytes: Long
    )

    private val assets = listOf(
        ModelAsset("vision_encoder_int8.onnx", 80L * MB, 115L * MB),
        ModelAsset("encoder_model_int8.onnx", 65L * MB, 105L * MB),
        ModelAsset("decoder_model_int8.onnx", 110L * MB, 170L * MB),
        ModelAsset("vocab.json", 64L, 20L * MB),
        ModelAsset("tokenizer.json", 64L, 20L * MB),
        ModelAsset("tokenizer_config.json", 2L, 2L * MB),
        ModelAsset("special_tokens_map.json", 2L, 2L * MB)
    )

    private const val MB = 1024L * 1024L

    fun ensureAvailable(
        context: Context,
        onProgress: (GoClickDownloadProgress) -> Unit = {}
    ): GoClickModelFiles {
        val directory = File(context.applicationContext.filesDir, "goclick_models")
        if (!directory.exists() && !directory.mkdirs()) {
            error("تعذر إنشاء مجلد نموذج الرؤية")
        }

        assets.forEachIndexed { index, asset ->
            val destination = File(directory, asset.name)
            if (!isValidCachedFile(destination, asset)) {
                downloadAtomically(asset, destination) { downloaded, expected ->
                    onProgress(
                        GoClickDownloadProgress(
                            asset.name,
                            downloaded,
                            expected,
                            index,
                            assets.size
                        )
                    )
                }
            }
            onProgress(
                GoClickDownloadProgress(
                    asset.name,
                    destination.length(),
                    destination.length(),
                    index + 1,
                    assets.size
                )
            )
        }

        return GoClickModelFiles(
            directory = directory,
            visionEncoder = File(directory, "vision_encoder_int8.onnx"),
            textEncoder = File(directory, "encoder_model_int8.onnx"),
            decoder = File(directory, "decoder_model_int8.onnx")
        )
    }

    private fun isValidCachedFile(file: File, asset: ModelAsset): Boolean =
        file.isFile && file.length() in asset.minimumBytes..asset.maximumBytes

    private fun downloadAtomically(
        asset: ModelAsset,
        destination: File,
        onProgress: (Long, Long?) -> Unit
    ) {
        val temporary = File(destination.parentFile, "${asset.name}.download")
        temporary.delete()

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(REPOSITORY + asset.name + "?download=true")
                .openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", "SAHAB-Android/1.0")
                setRequestProperty("Accept", "application/octet-stream")
            }

            val status = connection.responseCode
            if (status !in 200..299) {
                error("تعذر تنزيل ${asset.name}: HTTP $status")
            }

            val expected = connection.contentLengthLong.takeIf { it > 0L }
            if (expected != null && expected !in asset.minimumBytes..asset.maximumBytes) {
                error("حجم ملف النموذج غير متوقع: ${asset.name}")
            }

            var total = 0L
            BufferedInputStream(connection.inputStream, BUFFER_SIZE).use { input ->
                BufferedOutputStream(FileOutputStream(temporary), BUFFER_SIZE).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > asset.maximumBytes) {
                            error("تجاوز ملف النموذج الحد المسموح: ${asset.name}")
                        }
                        output.write(buffer, 0, count)
                        onProgress(total, expected)
                    }
                    output.flush()
                }
            }

            if (total !in asset.minimumBytes..asset.maximumBytes) {
                error("ملف النموذج غير مكتمل أو غير صالح: ${asset.name}")
            }
            if (expected != null && total != expected) {
                error("اكتمل تنزيل غير مطابق للحجم المعلن: ${asset.name}")
            }

            if (destination.exists() && !destination.delete()) {
                error("تعذر استبدال ملف النموذج: ${asset.name}")
            }
            if (!temporary.renameTo(destination)) {
                error("تعذر تثبيت ملف النموذج: ${asset.name}")
            }
        } catch (error: Exception) {
            temporary.delete()
            throw error
        } finally {
            connection?.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(BUFFER_SIZE).use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
