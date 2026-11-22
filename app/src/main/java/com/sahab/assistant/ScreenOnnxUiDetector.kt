package com.sahab.assistant

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.lang.reflect.Array as ReflectArray
import java.nio.FloatBuffer
import java.security.MessageDigest
import java.util.concurrent.Executors

internal data class ScreenOnnxDetectionResult(
    val candidates: List<ScreenVisualCandidate>,
    val available: Boolean,
    val failureMessage: String? = null
)

/**
 * Lazy optional one-class NAV_001 detector.
 *
 * Model weights are not bundled in the APK. The only accepted model is an
 * INT8 YOLOv8-Nano export with a strict 5 MB size budget and a metadata file
 * containing provenance, SHA-256 and held-out device/accuracy measurements.
 */
internal object ScreenOnnxUiDetector {
    private const val MODEL_DIRECTORY = "nav_001"
    private const val MODEL_FILE = "nav_001_yolo_int8.onnx"
    private const val METADATA_FILE = "nav_001_yolo_int8.metadata.json"
    private const val MAX_MODEL_BYTES = 5_000_000L
    private const val MAX_METADATA_BYTES = 64 * 1024
    private const val INPUT_SIZE = 640
    private const val MIN_SCORE = 0.18f
    private const val MAX_DETECTIONS = 80

    private val inferenceExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val environment: OrtEnvironment by lazy { OrtEnvironment.getEnvironment() }
    private val lock = Any()
    @Volatile private var cachedSession: OrtSession? = null
    @Volatile private var cachedSessionOptions: OrtSession.SessionOptions? = null
    @Volatile private var cachedModelPath: String? = null
    @Volatile private var cachedModelModified: Long = -1L
    @Volatile private var cachedModelSha256: String? = null
    @Volatile private var cachedInputName: String? = null
    @Volatile private var cachedOutputName: String? = null

    fun isModelInstalled(context: Context): Boolean {
        val directory = modelDirectory(context)
        val model = File(directory, MODEL_FILE)
        val metadataFile = File(directory, METADATA_FILE)
        if (!model.isFile || !metadataFile.isFile ||
            model.length() !in 1L..MAX_MODEL_BYTES ||
            metadataFile.length() !in 1L..MAX_METADATA_BYTES.toLong()
        ) return false
        val config = runCatching {
            parseMetadata(JSONObject(metadataFile.readText(Charsets.UTF_8)))
        }.getOrNull() ?: return false
        config.modelSha256.isNotBlank()
    }

    /**
     * Installs a model selected by the user through a document picker.
     * A staged directory is verified before an atomic swap; the previous
     * working model is restored if the swap fails.
     */
    fun installModelFromUris(
        context: Context,
        modelUri: Uri,
        metadataUri: Uri
    ): Boolean {
        val resolver = context.applicationContext.contentResolver
        val base = File(context.applicationContext.filesDir, "models")
        if (!base.exists() && !base.mkdirs()) return false
        val staging = File(base, ".$MODEL_DIRECTORY.installing")
        val target = File(base, MODEL_DIRECTORY)
        val backup = File(base, ".$MODEL_DIRECTORY.previous")
        staging.deleteRecursively()
        if (!staging.mkdirs()) return false

        return try {
            val metadataBytes = resolver.openInputStream(metadataUri)?.use {
                readBounded(it, MAX_METADATA_BYTES)
            } ?: error("تعذر قراءة بيانات النموذج")
            val config = parseMetadata(JSONObject(String(metadataBytes, Charsets.UTF_8)))
            val stagedMetadata = File(staging, METADATA_FILE)
            stagedMetadata.writeBytes(metadataBytes)

            val stagedModel = File(staging, MODEL_FILE)
            val actualSha = resolver.openInputStream(modelUri)?.use {
                copyBoundedAndHash(it, stagedModel, MAX_MODEL_BYTES)
            } ?: error("تعذر قراءة ملف النموذج")
            require(actualSha == config.modelSha256) { "بصمة SHA-256 للنموذج غير مطابقة" }
            require(validateModelGraph(stagedModel)) { "بنية ONNX لا تطابق نموذج NAV_001" }

            backup.deleteRecursively()
            val hadPrevious = target.exists()
            if (hadPrevious && !target.renameTo(backup)) {
                error("تعذر حفظ النموذج السابق قبل الاستبدال")
            }
            if (!staging.renameTo(target)) {
                if (hadPrevious) backup.renameTo(target)
                error("تعذر تثبيت النموذج الجديد")
            }
            backup.deleteRecursively()
            invalidateCachedSession()
            true
        } catch (_: Exception) {
            staging.deleteRecursively()
            if (!target.exists() && backup.exists()) backup.renameTo(target)
            false
        }
    }

    fun detectAsync(
        context: Context,
        source: Bitmap,
        callback: (ScreenOnnxDetectionResult) -> Unit
    ) {
        val appContext = context.applicationContext
        inferenceExecutor.execute {
            val result = detect(appContext, source)
            mainHandler.post { callback(result) }
        }
    }

    /** Call from a worker thread; inference is serialized on one cached session. */
    fun detect(context: Context, source: Bitmap): ScreenOnnxDetectionResult {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) {
            return unavailable("صورة الشاشة غير صالحة")
        }
        val directory = modelDirectory(context)
        val modelFile = File(directory, MODEL_FILE)
        val metadataFile = File(directory, METADATA_FILE)
        if (!modelFile.isFile || !metadataFile.isFile) {
            return unavailable("نموذج NAV_001 الاختياري غير مثبت")
        }
        if (modelFile.length() !in 1L..MAX_MODEL_BYTES ||
            metadataFile.length() !in 1L..MAX_METADATA_BYTES
        ) return unavailable("حجم نموذج NAV_001 يتجاوز الميزانية")

        val config = runCatching {
            parseMetadata(JSONObject(metadataFile.readText(Charsets.UTF_8)))
        }.getOrElse { return unavailable("بيانات نموذج NAV_001 غير صالحة") }

        val sessionState = ensureSession(modelFile, config)
            ?: return unavailable("تعذر تحميل نموذج NAV_001 أو التحقق من سلامته")
        val prepared = ScreenVisionPreprocessor.prepare(source, INPUT_SIZE, INPUT_SIZE)
            ?: return unavailable("تعذر تجهيز صورة الشاشة للنموذج الصغير")

        return try {
            val input = bitmapToNchw(prepared.bitmap)
            OnnxTensor.createTensor(
                environment,
                FloatBuffer.wrap(input),
                longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
            ).use { tensor ->
                sessionState.session.run(mapOf(sessionState.inputName to tensor)).use { outputs ->
                    val output = outputs.get(sessionState.outputName).orElse(null) as? OnnxTensor
                        ?: error("مخرج NAV_001 غير متاح")
                    val shape = (output.info as? TensorInfo)?.shape
                        ?: error("أبعاد مخرج NAV_001 غير معروفة")
                    val detections = ScreenOnnxOutputDecoder.decodeNav001(
                        values = flattenNumeric(output.value),
                        shape = shape
                    )
                    val candidates = ScreenVisionDecoder.decode(
                        detections = detections,
                        transform = prepared.transform,
                        classLabels = listOf("NAV_001"),
                        confidenceThreshold = MIN_SCORE,
                        maxDetections = MAX_DETECTIONS
                    )
                    ScreenOnnxDetectionResult(candidates, available = true)
                }
            }
        } catch (error: Exception) {
            unavailable("فشل استدلال NAV_001: ${error.message ?: "خطأ غير معروف"}")
        } finally {
            if (!prepared.bitmap.isRecycled) prepared.bitmap.recycle()
        }
    }

    private fun parseMetadata(metadata: JSONObject): ModelConfig {
        require(metadata.optString("architecture") == "yolov8n-int8")
        require(metadata.optString("class_id") == "NAV_001")
        require(metadata.optString("output_format") == "yolov8-single-class")
        require(metadata.optString("input_color") == "RGB")

        val input = metadata.getJSONArray("input_shape")
        require(input.length() == 4)
        require(input.getInt(0) == 1 && input.getInt(1) == 3)
        require(input.getInt(2) == INPUT_SIZE && input.getInt(3) == INPUT_SIZE)
        val range = metadata.getJSONArray("input_range")
        require(range.length() == 2 && range.getDouble(0) == 0.0 && range.getDouble(1) == 1.0)

        val sha = metadata.getString("model_sha256").lowercase()
        require(sha.matches(Regex("[a-f0-9]{64}")))
        val source = metadata.getString("source_url").trim()
        val license = metadata.getString("license_id").trim()
        val provenanceSha = metadata.getString("dataset_provenance_sha256").lowercase()
        require(source.isNotBlank() && license.isNotBlank())
        require(provenanceSha.matches(Regex("[a-f0-9]{64}")))

        val validation = metadata.getJSONObject("validation")
        val precision = validation.getDouble("precision")
        val recall = validation.getDouble("recall")
        val p95LatencyMs = validation.getDouble("p95_latency_ms")
        val peakRamMb = validation.getDouble("peak_ram_mb")
        require(precision.isFinite() && precision >= 0.95)
        require(recall.isFinite() && recall >= 0.85)
        require(p95LatencyMs.isFinite() && p95LatencyMs <= 150.0)
        require(peakRamMb.isFinite() && peakRamMb <= 64.0)

        return ModelConfig(sha)
    }

    private fun ensureSession(model: File, config: ModelConfig): SessionState? = synchronized(lock) {
        if (cachedSession != null &&
            cachedModelPath == model.absolutePath &&
            cachedModelModified == model.lastModified() &&
            cachedModelSha256 == config.modelSha256 &&
            cachedInputName != null && cachedOutputName != null
        ) {
            return@synchronized SessionState(
                cachedSession!!, cachedInputName!!, cachedOutputName!!
            )
        }

        runCatching {
            require(sha256(model) == config.modelSha256)
            runCatching { cachedSession?.close() }
            cachedSession = null
            runCatching { cachedSessionOptions?.close() }
            cachedSessionOptions = null

            val options = OrtSession.SessionOptions()
            var createdSession: OrtSession? = null
            try {
                options.setIntraOpNumThreads(2)
                val session = environment.createSession(model.absolutePath, options)
                createdSession = session
                val input = session.inputInfo.entries.singleOrNull()
                    ?: error("يجب أن يحتوي نموذج NAV_001 على مدخل واحد")
                val inputShape = (input.value.info as? TensorInfo)?.shape
                    ?: error("مدخل NAV_001 ليس Tensor")
                require(inputShape.contentEquals(longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())))

                val output = session.outputInfo.entries.singleOrNull()
                    ?: error("يجب أن يحتوي نموذج NAV_001 على مخرج واحد")
                val outputShape = (output.value.info as? TensorInfo)?.shape
                    ?: error("مخرج NAV_001 ليس Tensor")
                require(outputShape.size == 3 && outputShape[0] == 1L)
                require(outputShape[1] == 5L || outputShape[2] == 5L)

                cachedSession = session
                cachedSessionOptions = options
                cachedModelPath = model.absolutePath
                cachedModelModified = model.lastModified()
                cachedModelSha256 = config.modelSha256
                cachedInputName = input.key
                cachedOutputName = output.key
                SessionState(session, input.key, output.key)
            } catch (error: Exception) {
                createdSession?.close()
                options.close()
                throw error
            }
        }.getOrNull()
    }

    private fun validateModelGraph(model: File): Boolean = runCatching {
        val options = OrtSession.SessionOptions()
        var session: OrtSession? = null
        try {
            val created = environment.createSession(model.absolutePath, options)
            session = created
            val input = created.inputInfo.entries.singleOrNull() ?: error("input")
            val inputShape = (input.value.info as? TensorInfo)?.shape ?: error("input tensor")
            require(inputShape.contentEquals(longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())))
            val output = created.outputInfo.entries.singleOrNull() ?: error("output")
            val outputShape = (output.value.info as? TensorInfo)?.shape ?: error("output tensor")
            require(outputShape.size == 3 && outputShape[0] == 1L)
            require(outputShape[1] == 5L || outputShape[2] == 5L)
            true
        } finally {
            session?.close()
            options.close()
        }
    }.getOrDefault(false)

    private fun bitmapToNchw(bitmap: Bitmap): FloatArray {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val planeSize = width * height
        val output = FloatArray(planeSize * 3)
        for (index in pixels.indices) {
            val color = pixels[index]
            output[index] = ((color shr 16) and 0xFF) / 255f
            output[planeSize + index] = ((color shr 8) and 0xFF) / 255f
            output[planeSize * 2 + index] = (color and 0xFF) / 255f
        }
        return output
    }

    private fun flattenNumeric(value: Any): FloatArray {
        val values = ArrayList<Float>()
        fun visit(item: Any?) {
            if (item == null) return
            when {
                item is Number -> values.add(item.toFloat())
                item.javaClass.isArray -> {
                    for (index in 0 until ReflectArray.getLength(item)) {
                        visit(ReflectArray.get(item, index))
                    }
                }
                else -> error("نوع Tensor غير مدعوم: ${item.javaClass.name}")
            }
        }
        visit(value)
        return values.toFloatArray()
    }

    private fun copyBoundedAndHash(
        input: InputStream,
        destination: File,
        maxBytes: Long
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        FileOutputStream(destination).use { output ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= maxBytes) { "ملف النموذج يتجاوز 5 MB" }
                digest.update(buffer, 0, count)
                output.write(buffer, 0, count)
            }
        }
        require(total > 0L)
        return digest.digest().toHex()
    }

    private fun readBounded(input: InputStream, maxBytes: Int): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= maxBytes) { "ملف بيانات النموذج كبير جداً" }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { byte -> "%02x".format(byte) }

    private fun modelDirectory(context: Context): File =
        File(File(context.applicationContext.filesDir, "models"), MODEL_DIRECTORY)

    private fun invalidateCachedSession() = synchronized(lock) {
        runCatching { cachedSession?.close() }
        cachedSession = null
        runCatching { cachedSessionOptions?.close() }
        cachedSessionOptions = null
        cachedModelPath = null
        cachedModelModified = -1L
        cachedModelSha256 = null
        cachedInputName = null
        cachedOutputName = null
    }

    private fun unavailable(message: String) =
        ScreenOnnxDetectionResult(emptyList(), available = false, failureMessage = message)

    private data class ModelConfig(val modelSha256: String)

    private data class SessionState(
        val session: OrtSession,
        val inputName: String,
        val outputName: String
    )
}
