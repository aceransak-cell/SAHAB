package com.sahab.assistant

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import org.json.JSONObject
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
 * ONNX adapter for SAHAB's existing Faster R-CNN MobileNetV3 export.
 *
 * Expected app-private files:
 * filesDir/models/sahab_vision_300.onnx
 * filesDir/models/sahab_vision_300.metadata.json
 *
 * The metadata is emitted by tools/vision/export_onnx.py and carries the
 * canonical class map and held-out calibration temperature. This adapter
 * intentionally does not pretend that the existing model is YOLO.
 */
internal object ScreenOnnxUiDetector {
    private const val MODEL_FILE = "sahab_vision_300.onnx"
    private const val METADATA_FILE = "sahab_vision_300.metadata.json"
    private const val MAX_MODEL_BYTES = 32L * 1024L * 1024L
    private const val INPUT_SIZE = 960
    private const val CLASS_COUNT = 300
    private const val MAX_REGIONS = 300
    private const val MIN_SCORE = 0.18f

    private val inferenceExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val environment: OrtEnvironment by lazy { OrtEnvironment.getEnvironment() }
    private val lock = Any()
    @Volatile private var cachedSession: OrtSession? = null
    @Volatile private var cachedSessionOptions: OrtSession.SessionOptions? = null
    @Volatile private var cachedModelPath: String? = null
    @Volatile private var cachedModelModified: Long = -1L
    @Volatile private var cachedInputName: String? = null
    @Volatile private var cachedOutputNames: Map<String, String> = emptyMap()
    @Volatile private var cachedLabels: List<String> = emptyList()
    @Volatile private var cachedTemperature: Float = 1f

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
        val metadataFile = File(modelDirectory, METADATA_FILE)
        if (!modelFile.isFile || !metadataFile.isFile) {
            return unavailable("نموذج الرؤية المدرّب غير مثبت بعد")
        }
        if (modelFile.length() !in 1L..MAX_MODEL_BYTES ||
            metadataFile.length() !in 1L..128L * 1024L
        ) {
            return unavailable("حجم ملفات نموذج الرؤية خارج الحدود المسموحة")
        }

        val metadata = runCatching {
            JSONObject(metadataFile.readText(Charsets.UTF_8))
        }.getOrElse {
            return unavailable("ملف بيانات نموذج الرؤية غير صالح")
        }
        val modelConfig = parseModelMetadata(metadata)
            ?: return unavailable("بنية النموذج أو خريطة فئاته لا تطابق مواصفات سحاب")

        val sessionState = ensureSession(modelFile, modelConfig)
            ?: return unavailable("تعذر تحميل نموذج ONNX أو التحقق من مداخله ومخارجه")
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
                    fun output(name: String): OnnxTensor =
                        outputs.get(sessionState.outputNames.getValue(name)).orElse(null) as? OnnxTensor
                            ?: error("مخرج النموذج مفقود أو ليس Tensor: $name")

                    val boxes = flattenNumeric(output("boxes_xyxy").value)
                    val scores = flattenNumeric(output("scores").value)
                    val classIds = flattenNumeric(output("class_ids").value)
                    val logits = flattenNumeric(output("class_logits").value)
                    val detections = decodeRegionOutputs(
                        boxes = boxes,
                        scores = scores,
                        classIds = classIds,
                        classLogits = logits
                    )
                    val candidates = ScreenVisionDecoder.decode(
                        detections = detections,
                        transform = prepared.transform,
                        classLabels = modelConfig.labels,
                        confidenceThreshold = MIN_SCORE,
                        maxDetections = MAX_REGIONS,
                        temperature = modelConfig.classTemperature,
                        calibrated = true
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

    private fun parseModelMetadata(metadata: JSONObject): ModelConfig? = runCatching {
        require(
            metadata.optString("architecture") ==
                "torchvision-fasterrcnn-mobilenet-v3-large-fpn"
        )
        require(metadata.optBoolean("class_posterior_calibrated", false))
        require(metadata.optString("input_color") == "RGB")

        val input = metadata.getJSONArray("input")
        require(input.length() == 4)
        require(input.getInt(0) == 1 && input.getInt(1) == 3)
        require(input.getInt(2) == INPUT_SIZE && input.getInt(3) == INPUT_SIZE)

        val classMap = metadata.getJSONObject("class_map")
        val labels = (1..CLASS_COUNT).map { trainId ->
            classMap.getString(trainId.toString()).trim().uppercase()
        }
        require(labels.size == CLASS_COUNT && labels.toSet().size == CLASS_COUNT)
        require(labels.all { ScreenVisualClassCatalog.findById(it) != null })

        val outputs = metadata.getJSONObject("outputs")
        require(outputs.has("boxes_xyxy"))
        require(outputs.has("scores"))
        require(outputs.has("class_ids"))
        require(outputs.has("class_logits"))

        val temperature = metadata.getDouble("class_temperature").toFloat()
        require(temperature.isFinite() && temperature in 0.05f..20f)
        ModelConfig(labels, temperature)
    }.getOrNull()

    private fun ensureSession(model: File, config: ModelConfig): SessionState? = synchronized(lock) {
        if (cachedSession != null &&
            cachedModelPath == model.absolutePath &&
            cachedModelModified == model.lastModified() &&
            cachedLabels == config.labels &&
            cachedTemperature == config.classTemperature &&
            cachedOutputNames.size == 4 &&
            cachedInputName != null
        ) {
            return@synchronized SessionState(
                cachedSession!!, cachedInputName!!, cachedOutputNames
            )
        }

        runCatching {
            cachedSession?.close()
            cachedSession = null
            cachedSessionOptions?.close()
            cachedSessionOptions = null

            val options = OrtSession.SessionOptions()
            var session: OrtSession? = null
            try {
                options.setIntraOpNumThreads(2)
                val createdSession = environment.createSession(model.absolutePath, options)
                session = createdSession

                val input = createdSession.inputInfo.entries.singleOrNull()
                    ?: error("يجب أن يحتوي النموذج على مدخل واحد")
                val inputShape = (input.value.info as? TensorInfo)?.shape
                    ?: error("مدخل النموذج ليس Tensor")
                require(inputShape.contentEquals(longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())))

                val expectedOutputs = setOf("boxes_xyxy", "scores", "class_ids", "class_logits")
                require(createdSession.outputNames == expectedOutputs)
                val outputShapes = createdSession.outputInfo.mapValues { (_, node) ->
                    (node.info as? TensorInfo)?.shape ?: error("مخرج غير Tensor")
                }
                require(outputShapes["boxes_xyxy"]?.contentEquals(longArrayOf(MAX_REGIONS.toLong(), 4L)) == true)
                require(outputShapes["scores"]?.contentEquals(longArrayOf(MAX_REGIONS.toLong())) == true)
                require(outputShapes["class_ids"]?.contentEquals(longArrayOf(MAX_REGIONS.toLong())) == true)
                require(outputShapes["class_logits"]?.contentEquals(
                    longArrayOf(MAX_REGIONS.toLong(), CLASS_COUNT.toLong())
                ) == true)

                val outputNames = expectedOutputs.associateWith { it }
                cachedSession = createdSession
                cachedSessionOptions = options
                cachedModelPath = model.absolutePath
                cachedModelModified = model.lastModified()
                cachedInputName = input.key
                cachedOutputNames = outputNames
                cachedLabels = config.labels
                cachedTemperature = config.classTemperature
                SessionState(createdSession, input.key, outputNames)
            } catch (error: Exception) {
                session?.close()
                options.close()
                throw error
            }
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

    internal fun decodeRegionOutputs(
        boxes: FloatArray,
        scores: FloatArray,
        classIds: FloatArray,
        classLogits: FloatArray
    ): List<ScreenRawDetection> {
        if (boxes.size != MAX_REGIONS * 4 ||
            scores.size != MAX_REGIONS ||
            classIds.size != MAX_REGIONS ||
            classLogits.size != MAX_REGIONS * CLASS_COUNT
        ) return emptyList()

        val detections = ArrayList<ScreenRawDetection>()
        for (index in 0 until MAX_REGIONS) {
            val score = scores[index]
            val classIdValue = classIds[index]
            if (!score.isFinite() || score !in MIN_SCORE..1f ||
                !classIdValue.isFinite() || classIdValue != classIdValue.toInt().toFloat()
            ) continue
            val classIndex = classIdValue.toInt()
            if (classIndex !in 0 until CLASS_COUNT) continue

            val offset = index * 4
            val coordinates = boxes.sliceArray(offset until offset + 4)
            if (coordinates.any { !it.isFinite() }) continue
            val bounds = ScreenElementBounds(
                coordinates[0].toInt(), coordinates[1].toInt(),
                coordinates[2].toInt(), coordinates[3].toInt()
            )
            if (!bounds.isValid) continue

            val logitsOffset = index * CLASS_COUNT
            val logits = classLogits.sliceArray(logitsOffset until logitsOffset + CLASS_COUNT)
            if (logits.any { !it.isFinite() }) continue
            detections.add(
                ScreenRawDetection(
                    bounds = bounds,
                    confidence = score,
                    classIndex = classIndex,
                    classLogits = logits.toList()
                )
            )
        }
        return detections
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

    private data class ModelConfig(
        val labels: List<String>,
        val classTemperature: Float
    )

    private data class SessionState(
        val session: OrtSession,
        val inputName: String,
        val outputNames: Map<String, String>
    )
}
