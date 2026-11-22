package com.sahab.assistant

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Handler
import android.os.Looper
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.FloatBuffer
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal data class ScreenOnnxClassificationResult(
    val candidates: List<ScreenVisualCandidate>,
    val available: Boolean,
    val failureMessage: String? = null
)

/**
 * Optional NAV_001 candidate-crop classifier using MobileNetV3-Small INT8.
 * Accessibility supplies candidate geometry; this model only classifies crops.
 * It is not a full-screen detector and never creates a tap coordinate by itself.
 */
internal object ScreenOnnxUiClassifier {
    private const val MODEL_DIRECTORY = "nav_001"
    private const val MODEL_FILE = "sahab_nav001_int8.onnx"
    private const val METADATA_FILE = "model_metadata.json"
    private const val MAX_MODEL_BYTES = 5_000_000L
    private const val MAX_METADATA_BYTES = 64 * 1024
    private const val INPUT_SIZE = 224
    private const val MAX_CANDIDATES = 8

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
        return runCatching {
            val config = parseMetadata(JSONObject(metadataFile.readText(Charsets.UTF_8)))
            model.length() == config.modelSizeBytes
        }.getOrDefault(false)
    }

    /** Installs a selected model/metadata pair with SHA-256 verification and rollback. */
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
            File(staging, METADATA_FILE).writeBytes(metadataBytes)

            val stagedModel = File(staging, MODEL_FILE)
            val actualSha = resolver.openInputStream(modelUri)?.use {
                copyBoundedAndHash(it, stagedModel, MAX_MODEL_BYTES)
            } ?: error("تعذر قراءة ملف النموذج")
            require(actualSha == config.modelSha256)
            require(stagedModel.length() == config.modelSizeBytes)
            require(validateModelGraph(stagedModel))

            backup.deleteRecursively()
            val hadPrevious = target.exists()
            if (hadPrevious && !target.renameTo(backup)) error("تعذر حفظ النموذج السابق")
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

    fun classifyAsync(
        context: Context,
        source: Bitmap,
        snapshot: ScreenSemanticSnapshot,
        callback: (ScreenOnnxClassificationResult) -> Unit
    ) {
        val appContext = context.applicationContext
        inferenceExecutor.execute {
            val result = classify(appContext, source, snapshot)
            mainHandler.post { callback(result) }
        }
    }

    /** Call from a worker thread. Only small, visible, actionable top-bar candidates are scored. */
    fun classify(
        context: Context,
        source: Bitmap,
        snapshot: ScreenSemanticSnapshot
    ): ScreenOnnxClassificationResult {
        if (source.isRecycled || source.width <= 0 || source.height <= 0 ||
            snapshot.screenWidth <= 0 || snapshot.screenHeight <= 0
        ) return unavailable("صورة الشاشة أو أبعادها غير صالحة")

        val directory = modelDirectory(context)
        val modelFile = File(directory, MODEL_FILE)
        val metadataFile = File(directory, METADATA_FILE)
        if (!modelFile.isFile || !metadataFile.isFile) {
            return unavailable("مصنف NAV_001 الاختياري غير مثبت")
        }
        if (modelFile.length() !in 1L..MAX_MODEL_BYTES ||
            metadataFile.length() !in 1L..MAX_METADATA_BYTES.toLong()
        ) return unavailable("حجم ملفات مصنف NAV_001 يتجاوز الميزانية")

        val config = runCatching {
            parseMetadata(JSONObject(metadataFile.readText(Charsets.UTF_8)))
        }.getOrElse { return unavailable("بيانات مصنف NAV_001 غير صالحة") }
        if (modelFile.length() != config.modelSizeBytes) {
            return unavailable("حجم النموذج لا يطابق بياناته الوصفية")
        }
        val sessionState = ensureSession(modelFile, config)
            ?: return unavailable("تعذر تحميل مصنف NAV_001 أو التحقق من بصمته")

        val elements = candidateElements(snapshot)
        if (elements.isEmpty()) return ScreenOnnxClassificationResult(emptyList(), available = true)

        val candidates = mutableListOf<ScreenVisualCandidate>()
        for (element in elements) {
            val crop = createCandidateCrop(source, snapshot, element) ?: continue
            val backProbability = try {
                classifyCrop(sessionState, crop)
            } finally {
                if (!crop.isRecycled) crop.recycle()
            } ?: continue

            if (backProbability < config.threshold) continue
            val bounds = NormalizedScreenRect(
                element.bounds.left.toFloat() / snapshot.screenWidth,
                element.bounds.top.toFloat() / snapshot.screenHeight,
                element.bounds.right.toFloat() / snapshot.screenWidth,
                element.bounds.bottom.toFloat() / snapshot.screenHeight
            ).clamp() ?: continue
            val label = ScreenVisualClassCatalog.findById("NAV_001")?.labelAr ?: "رجوع"
            candidates += ScreenVisualCandidate(
                id = "nav001-${element.id}",
                bounds = bounds,
                role = ScreenVisualRole.NAVIGATION,
                caption = label,
                confidence = backProbability,
                source = ScreenPerceptionSource.VISUAL_MODEL,
                modelLabel = "NAV_001"
            )
        }
        return ScreenOnnxClassificationResult(candidates, available = true)
    }

    private fun candidateElements(snapshot: ScreenSemanticSnapshot): List<ScreenElementSnapshot> {
        val minimum = (12f * snapshot.density).roundToInt().coerceAtLeast(12)
        val maximum = (128f * snapshot.density).roundToInt().coerceAtLeast(128)
        return snapshot.elements.asSequence()
            .filter { it.visible && it.actionable && !it.password && !it.editable && !it.scrollable }
            .filter { it.bounds.isValid }
            .filter { it.bounds.top <= snapshot.screenHeight * 0.35f }
            .filter {
                it.bounds.width in minimum..maximum &&
                    it.bounds.height in minimum..maximum
            }
            .sortedWith(
                compareBy<ScreenElementSnapshot> { it.bounds.top }
                    .thenBy { min(it.bounds.left, snapshot.screenWidth - it.bounds.right) }
                    .thenBy { it.bounds.left }
            )
            .take(MAX_CANDIDATES)
            .toList()
    }

    private fun createCandidateCrop(
        source: Bitmap,
        snapshot: ScreenSemanticSnapshot,
        element: ScreenElementSnapshot
    ): Bitmap? {
        if (source.isRecycled) return null
        val scaleX = source.width.toFloat() / snapshot.screenWidth
        val scaleY = source.height.toFloat() / snapshot.screenHeight
        val paddingX = max(2f, element.bounds.width * scaleX * 0.15f)
        val paddingY = max(2f, element.bounds.height * scaleY * 0.15f)
        val left = ((element.bounds.left * scaleX) - paddingX).toInt().coerceIn(0, source.width - 1)
        val top = ((element.bounds.top * scaleY) - paddingY).toInt().coerceIn(0, source.height - 1)
        val right = ((element.bounds.right * scaleX) + paddingX).roundToInt().coerceIn(left + 1, source.width)
        val bottom = ((element.bounds.bottom * scaleY) + paddingY).roundToInt().coerceIn(top + 1, source.height)
        val sourceRect = Rect(left, top, right, bottom)
        val cropWidth = sourceRect.width()
        val cropHeight = sourceRect.height()
        if (cropWidth <= 0 || cropHeight <= 0) return null

        val scale = min(INPUT_SIZE.toFloat() / cropWidth, INPUT_SIZE.toFloat() / cropHeight)
        val destinationWidth = (cropWidth * scale).roundToInt().coerceIn(1, INPUT_SIZE)
        val destinationHeight = (cropHeight * scale).roundToInt().coerceIn(1, INPUT_SIZE)
        val destinationLeft = (INPUT_SIZE - destinationWidth) / 2
        val destinationTop = (INPUT_SIZE - destinationHeight) / 2
        val destinationRect = RectF(
            destinationLeft.toFloat(),
            destinationTop.toFloat(),
            (destinationLeft + destinationWidth).toFloat(),
            (destinationTop + destinationHeight).toFloat()
        )

        return runCatching {
            Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888).also { output ->
                val canvas = Canvas(output)
                canvas.drawColor(Color.rgb(16, 16, 16))
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(source, sourceRect, destinationRect, paint)
            }
        }.getOrNull()
    }

    private fun classifyCrop(sessionState: SessionState, crop: Bitmap): Float? {
        val input = bitmapToNchw(crop)
        return OnnxTensor.createTensor(
            environment,
            FloatBuffer.wrap(input),
            longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
        ).use { tensor ->
            sessionState.session.run(mapOf(sessionState.inputName to tensor)).use { outputs ->
                val output = outputs.get(sessionState.outputName).orElse(null) as? OnnxTensor
                    ?: return null
                ScreenBinaryClassifierScore.backProbability(flattenNumeric(output.value))
            }
        }
    }

    private fun parseMetadata(metadata: JSONObject): ModelConfig {
        require(metadata.optString("architecture") == "torchvision-mobilenet-v3-small")
        require(metadata.optString("class_id") == "NAV_001")
        require(metadata.optString("input_color") == "RGB")
        val labels = metadata.getJSONArray("labels")
        require(labels.length() == 2)
        require(labels.getString(0) == "not_back" && labels.getString(1) == "back")

        val input = metadata.getJSONArray("input")
        require(input.length() == 4)
        require(input.getInt(0) == 1 && input.getInt(1) == 3)
        require(input.getInt(2) == INPUT_SIZE && input.getInt(3) == INPUT_SIZE)
        val range = metadata.getJSONArray("input_range")
        require(range.length() == 2 &&
            kotlin.math.abs(range.getDouble(0) - (-2.118)) < 0.002 &&
            kotlin.math.abs(range.getDouble(1) - 2.640) < 0.002
        )
        val normalization = metadata.getJSONObject("input_normalization")
        val mean = normalization.getJSONArray("mean")
        val std = normalization.getJSONArray("std")
        require(mean.length() == 3 && std.length() == 3)
        require(kotlin.math.abs(mean.getDouble(0) - 0.485) < 0.0001)
        require(kotlin.math.abs(mean.getDouble(1) - 0.456) < 0.0001)
        require(kotlin.math.abs(mean.getDouble(2) - 0.406) < 0.0001)
        require(kotlin.math.abs(std.getDouble(0) - 0.229) < 0.0001)
        require(kotlin.math.abs(std.getDouble(1) - 0.224) < 0.0001)
        require(kotlin.math.abs(std.getDouble(2) - 0.225) < 0.0001)
        require(metadata.getJSONObject("outputs").has("class_logits"))

        val modelSha = metadata.getString("model_sha256").lowercase()
        val datasetSha = metadata.getString("dataset_provenance_sha256").lowercase()
        require(modelSha.matches(Regex("[a-f0-9]{64}")))
        require(datasetSha.matches(Regex("[a-f0-9]{64}")))
        require(metadata.getString("license_id") == "CC0-1.0")

        val sources = metadata.getJSONArray("sources")
        require(sources.length() > 0)
        for (index in 0 until sources.length()) {
            val source = sources.getJSONObject(index)
            require(source.getString("source_id").isNotBlank())
            require(source.getString("source_url").startsWith("https://"))
            require(source.getString("license_id") == "CC0-1.0")
        }

        val validation = metadata.getJSONObject("validation")
        require(validation.getBoolean("qualified"))
        val precision = validation.getDouble("precision")
        val recall = validation.getDouble("recall")
        val threshold = validation.getDouble("threshold").toFloat()
        val p95Latency = validation.getDouble("p95_latency_ms")
        val peakRam = validation.getDouble("peak_ram_mb")
        require(precision.isFinite() && precision >= 0.95)
        require(recall.isFinite() && recall >= 0.85)
        require(threshold.isFinite() && threshold in 0.05f..0.99f)
        require(p95Latency.isFinite() && p95Latency <= 150.0)
        require(peakRam.isFinite() && peakRam <= 64.0)
        val modelSizeBytes = metadata.getLong("model_size_bytes")
        require(modelSizeBytes in 1L..MAX_MODEL_BYTES)
        return ModelConfig(modelSha, threshold, modelSizeBytes)
    }

    private fun ensureSession(model: File, config: ModelConfig): SessionState? = synchronized(lock) {
        if (cachedSession != null &&
            cachedModelPath == model.absolutePath &&
            cachedModelModified == model.lastModified() &&
            cachedModelSha256 == config.modelSha256 &&
            cachedInputName != null && cachedOutputName != null
        ) {
            return@synchronized SessionState(cachedSession!!, cachedInputName!!, cachedOutputName!!)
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
                val input = session.inputInfo.entries.singleOrNull() ?: error("input")
                require(input.key == "candidate_rgb")
                val inputShape = (input.value.info as? TensorInfo)?.shape ?: error("input tensor")
                require(inputShape.size == 4)
                require(inputShape[0] == -1L || inputShape[0] == 1L)
                require(inputShape[1] == 3L && inputShape[2] == INPUT_SIZE.toLong() &&
                    inputShape[3] == INPUT_SIZE.toLong())

                val output = session.outputInfo.entries.singleOrNull() ?: error("output")
                require(output.key == "class_logits")
                val outputShape = (output.value.info as? TensorInfo)?.shape ?: error("output tensor")
                require(outputShape.size == 2)
                require(outputShape[0] == -1L || outputShape[0] == 1L)
                require(outputShape[1] == 2L)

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
            require(input.key == "candidate_rgb")
            val inputShape = (input.value.info as? TensorInfo)?.shape ?: error("input tensor")
            require(inputShape.size == 4)
            require(inputShape[0] == -1L || inputShape[0] == 1L)
            require(inputShape[1] == 3L && inputShape[2] == INPUT_SIZE.toLong() &&
                inputShape[3] == INPUT_SIZE.toLong())
            val output = created.outputInfo.entries.singleOrNull() ?: error("output")
            require(output.key == "class_logits")
            val outputShape = (output.value.info as? TensorInfo)?.shape ?: error("output tensor")
            require(outputShape.size == 2 && (outputShape[0] == -1L || outputShape[0] == 1L))
            require(outputShape[1] == 2L)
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
            val red = ((color shr 16) and 0xFF) / 255f
            val green = ((color shr 8) and 0xFF) / 255f
            val blue = (color and 0xFF) / 255f
            output[index] = (red - 0.485f) / 0.229f
            output[planeSize + index] = (green - 0.456f) / 0.224f
            output[planeSize * 2 + index] = (blue - 0.406f) / 0.225f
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
                    for (index in 0 until java.lang.reflect.Array.getLength(item)) {
                        visit(java.lang.reflect.Array.get(item, index))
                    }
                }
                else -> error("نوع Tensor غير مدعوم: ${item.javaClass.name}")
            }
        }
        visit(value)
        return values.toFloatArray()
    }

    private fun copyBoundedAndHash(input: InputStream, destination: File, maxBytes: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        FileOutputStream(destination).use { output ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= maxBytes)
                digest.update(buffer, 0, count)
                output.write(buffer, 0, count)
            }
        }
        require(total > 0L)
        return digest.digest().toHex()
    }

    private fun readBounded(input: InputStream, maxBytes: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= maxBytes)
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

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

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

    private fun modelDirectory(context: Context): File =
        File(File(context.applicationContext.filesDir, "models"), MODEL_DIRECTORY)

    private fun unavailable(message: String) =
        ScreenOnnxClassificationResult(emptyList(), available = false, failureMessage = message)

    private data class ModelConfig(
        val modelSha256: String,
        val threshold: Float,
        val modelSizeBytes: Long
    )
    private data class SessionState(
        val session: OrtSession,
        val inputName: String,
        val outputName: String
    )
}
