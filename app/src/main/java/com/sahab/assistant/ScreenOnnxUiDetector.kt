package com.sahab.assistant

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.io.File
import java.lang.reflect.Array as ReflectArray
import java.nio.FloatBuffer
import java.util.concurrent.Executors

internal data class ScreenOnnxDetectionResult(
    val candidates: List<ScreenVisualCandidate>,
    val available: Boolean,
    val failureMessage: String? = null
)

/**
 * Small-model ONNX Runtime adapter for a YOLOv8-style UI detector.
 *
 * Expected private app files:
 * filesDir/models/sahab_ui_yolo.onnx
 * filesDir/models/sahab_ui_yolo.labels
 *
 * The model must accept NCHW RGB float input [1,3,960,960] and emit
 * YOLOv8-style [1,4+classCount,N] or [1,N,4+classCount] output.
 * The labels file must contain the exact 300 canonical class IDs, one per line.
 * No model is bundled or silently downloaded by this component.
 */
internal object ScreenOnnxUiDetector {
    private const val MODEL_FILE = "sahab_ui_yolo.onnx"
    private const val LABEL_FILE = "sahab_ui_yolo.labels"
    private const val MAX_MODEL_BYTES = 32L * 1024L * 1024L
    private const val INPUT_SIZE = ScreenVisionPreprocessor.DEFAULT_INPUT_SIZE
    private const val CLASS_COUNT = 300
    private const val MIN_SCORE = 0.18f
    private const val MAX_RAW_DETECTIONS = 25_000

    private val inferenceExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val environment: OrtEnvironment by lazy { OrtEnvironment.getEnvironment() }
    private val lock = Any()
    @Volatile private var cachedSession: OrtSession? = null
    @Volatile private var cachedModelPath: String? = null
    @Volatile private var cachedModelModified: Long = -1L
    @Volatile private var cachedInputName: String? = null
    @Volatile private var cachedOutputName: String? = null
    @Volatile private var cachedLabels: List<String> = emptyList()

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

    /** Call from a worker thread; ONNX inference is synchronous. */
    fun detect(context: Context, source: Bitmap): ScreenOnnxDetectionResult {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) {
            return unavailable("صورة الشاشة غير صالحة")
        }
        val modelDirectory = File(context.applicationContext.filesDir, "models")
        val modelFile = File(modelDirectory, MODEL_FILE)
        val labelFile = File(modelDirectory, LABEL_FILE)
        if (!modelFile.isFile || !labelFile.isFile) {
            return unavailable("نموذج كشف عناصر الواجهة غير مثبت بعد")
        }
        if (modelFile.length() !in 1L..MAX_MODEL_BYTES) {
            return unavailable("حجم نموذج كشف الواجهة خارج الحد المسموح")
        }

        val labels = runCatching { labelFile.readLines().map(String::trim).filter(String::isNotEmpty) }
            .getOrElse { return unavailable("تعذر قراءة خريطة فئات نموذج الواجهة") }
        if (labels.size != CLASS_COUNT || labels.toSet().size != CLASS_COUNT ||
            labels.any { ScreenVisualClassCatalog.findById(it) == null }
        ) {
            return unavailable("خريطة الفئات لا تطابق الفئات القياسية الـ300")
        }

        val sessionState = ensureSession(modelFile, labels)
            ?: return unavailable("تعذر تحميل نموذج ONNX أو التحقق من مدخلاته ومخرجاته")
        val prepared = ScreenVisionPreprocessor.prepare(source, INPUT_SIZE, INPUT_SIZE)
            ?: return unavailable("تعذر تجهيز صورة الشاشة لمحرك الرؤية")

        return try {
            val input = bitmapToNchw(prepared.bitmap)
            OnnxTensor.createTensor(
                environment,
                FloatBuffer.wrap(input),
                longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
            ).use { tensor ->
                sessionState.session.run(mapOf(sessionState.inputName to tensor)).use { outputs ->
                    val value = outputs.get(sessionState.outputName).orElse(null)
                        ?: return unavailable("لم ينتج النموذج مخرج كشف")
                    val outputTensor = value as? OnnxTensor
                        ?: return unavailable("مخرج النموذج ليس Tensor")
                    val shape = (outputTensor.info as? TensorInfo)?.shape
                        ?: return unavailable("أبعاد مخرج النموذج غير معروفة")
                    val detections = decodeYoloV8(
                        flattenNumeric(outputTensor.value),
                        shape,
                        labels.size
                    )
                    val candidates = ScreenVisionDecoder.decode(
                        detections = detections,
                        transform = prepared.transform,
                        classLabels = labels,
                        confidenceThreshold = MIN_SCORE
                    )
                    ScreenOnnxDetectionResult(candidates, available = true)
                }
            }
        } catch (error: Exception) {
            unavailable("فشل استدلال ONNX: ${error.message ?: "خطأ غير معروف"}")
        } finally {
            if (!prepared.bitmap.isRecycled) prepared.bitmap.recycle()
        }
    }

    private fun ensureSession(model: File, labels: List<String>): SessionState? = synchronized(lock) {
        if (cachedSession != null &&
            cachedModelPath == model.absolutePath &&
            cachedModelModified == model.lastModified() &&
            cachedLabels == labels &&
            cachedInputName != null && cachedOutputName != null
        ) {
            return@synchronized SessionState(
                cachedSession!!, cachedInputName!!, cachedOutputName!!
            )
        }

        runCatching {
            cachedSession?.close()
            cachedSession = null
            val options = OrtSession.SessionOptions()
            options.setIntraOpNumThreads(2)
            val session = try {
                environment.createSession(model.absolutePath, options)
            } finally {
                options.close()
            }
            val input = session.inputInfo.entries.firstOrNull()
                ?: error("النموذج لا يحتوي مدخلاً")
            val output = session.outputInfo.entries.firstOrNull()
                ?: error("النموذج لا يحتوي مخرجاً")
            val inputShape = (input.value.info as? TensorInfo)?.shape
                ?: error("مدخل النموذج ليس Tensor")
            val outputShape = (output.value.info as? TensorInfo)?.shape
                ?: error("مخرج النموذج ليس Tensor")
            if (inputShape.size != 4 ||
                (inputShape[1] != -1L && inputShape[1] != 3L) ||
                (inputShape[2] != -1L && inputShape[2] != INPUT_SIZE.toLong()) ||
                (inputShape[3] != -1L && inputShape[3] != INPUT_SIZE.toLong())
            ) error("يتطلب النموذج مدخلاً NCHW بحجم 960×960 وثلاث قنوات")
            if (outputShape.size != 3 ||
                (outputShape[1] != (4 + labels.size).toLong() &&
                    outputShape[2] != (4 + labels.size).toLong())
            ) error("مخرج النموذج لا يطابق تنسيق YOLOv8 ذي 300 فئة")

            cachedSession = session
            cachedModelPath = model.absolutePath
            cachedModelModified = model.lastModified()
            cachedInputName = input.key
            cachedOutputName = output.key
            cachedLabels = labels.toList()
            SessionState(session, input.key, output.key)
        }.getOrNull()
    }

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

    internal fun decodeYoloV8(
        values: FloatArray,
        shape: LongArray,
        classCount: Int
    ): List<ScreenRawDetection> {
        if (shape.size != 3 || shape[0] != 1L) return emptyList()
        val channels = 4 + classCount
        val channelFirst = shape[1] == channels.toLong()
        val candidateCount = if (channelFirst) shape[2].toInt() else shape[1].toInt()
        if (candidateCount <= 0 || candidateCount > MAX_RAW_DETECTIONS ||
            values.size != channels * candidateCount
        ) return emptyList()

        fun value(candidate: Int, channel: Int): Float =
            if (channelFirst) values[channel * candidateCount + candidate]
            else values[candidate * channels + channel]

        val output = ArrayList<ScreenRawDetection>()
        for (index in 0 until candidateCount) {
            val centerX = value(index, 0)
            val centerY = value(index, 1)
            val width = value(index, 2)
            val height = value(index, 3)
            if (!centerX.isFinite() || !centerY.isFinite() ||
                !width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f
            ) continue

            var bestClass = -1
            var bestScore = 0f
            val scores = ArrayList<Float>(classCount)
            for (classIndex in 0 until classCount) {
                val score = value(index, 4 + classIndex)
                if (!score.isFinite() || score !in 0f..1f) {
                    scores.clear()
                    break
                }
                scores.add(score)
                if (score > bestScore) {
                    bestScore = score
                    bestClass = classIndex
                }
            }
            if (scores.size != classCount || bestClass < 0 || bestScore < MIN_SCORE) continue
            val bounds = ScreenElementBounds(
                (centerX - width / 2f).toInt(),
                (centerY - height / 2f).toInt(),
                (centerX + width / 2f).toInt(),
                (centerY + height / 2f).toInt()
            )
            if (!bounds.isValid) continue
            output.add(
                ScreenRawDetection(
                    bounds = bounds,
                    confidence = bestScore,
                    classIndex = bestClass,
                    classLogits = scores
                )
            )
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

    private fun unavailable(message: String) =
        ScreenOnnxDetectionResult(emptyList(), available = false, failureMessage = message)

    private data class SessionState(
        val session: OrtSession,
        val inputName: String,
        val outputName: String
    )
}
