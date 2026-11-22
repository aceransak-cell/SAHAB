package com.sahab.assistant

import android.content.Context
import android.graphics.Bitmap
import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Natural-language point grounding using the MIT-licensed GoClick/Florence-2 INT8
 * model. This predicts a point, not a verified tap target; callers must revalidate
 * it against a fresh accessibility snapshot before performing any action.
 *
 * All methods are blocking. Initialize and locate must run on a dedicated worker.
 */
internal class GoClickScreenGrounder : Closeable {
    private var environment: OrtEnvironment? = null
    private var visionSession: OrtSession? = null
    private var textSession: OrtSession? = null
    private var decoderSession: OrtSession? = null
    private var tokenizer: HuggingFaceTokenizer? = null
    private val initialized = AtomicBoolean(false)

    fun initialize(context: Context, onProgress: (GoClickDownloadProgress) -> Unit = {}) {
        if (initialized.get()) return
        val files = GoClickModelStore.ensureAvailable(context, onProgress)
        val env = OrtEnvironment.getEnvironment()
        val options = OrtSession.SessionOptions()
        options.setIntraOpNumThreads(DEFAULT_CPU_THREADS)
        options.setInterOpNumThreads(1)
        try {
            val vision = env.createSession(files.visionEncoder.absolutePath, options)
            val text = env.createSession(files.textEncoder.absolutePath, options)
            val decoder = env.createSession(files.decoder.absolutePath, options)
            val tokenizerInstance = HuggingFaceTokenizer.newInstance(
                files.directory.toPath(),
                emptyMap()
            )

            environment = env
            visionSession = vision
            textSession = text
            decoderSession = decoder
            tokenizer = tokenizerInstance
            initialized.set(true)
        } catch (error: Exception) {
            visionSession?.close()
            textSession?.close()
            decoderSession?.close()
            tokenizer?.close()
            visionSession = null
            textSession = null
            decoderSession = null
            tokenizer = null
            throw error
        } finally {
            options.close()
        }
    }

    fun locate(bitmap: Bitmap, targetDescription: String): ScreenGroundingPoint {
        check(initialized.get()) { "محرك تحديد العناصر البصري غير مهيأ" }
        require(!bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
            "صورة الشاشة غير صالحة"
        }
        val query = targetDescription.trim()
        require(query.length in 2..200) { "وصف العنصر يجب أن يكون بين حرفين و200 حرف" }

        val env = checkNotNull(environment)
        val vision = checkNotNull(visionSession)
        val text = checkNotNull(textSession)
        val decoder = checkNotNull(decoderSession)
        val tokenizerInstance = checkNotNull(tokenizer)

        val imageBuffer = preprocessImage(bitmap)
        val imageShape = longArrayOf(1, 3, IMAGE_SIZE.toLong(), IMAGE_SIZE.toLong())

        OnnxTensor.createTensor(env, imageBuffer, imageShape).use { imageTensor ->
            vision.run(mapOf("pixel_values" to imageTensor)).use { visionOutput ->
                val imageFeatures = visionOutput.get(0) as OnnxTensor
                val prompt = "I want to $query. Please locate the target element I should interact with. (Output the center coordinates of the target)"
                val encoded = tokenizerInstance.encode(prompt)
                val ids = encoded.ids.map { it.toLong() }.toLongArray()
                val attention = encoded.attentionMask.map { it.toLong() }.toLongArray()
                require(ids.isNotEmpty() && ids.size <= MAX_PROMPT_TOKENS) {
                    "وصف العنصر أطول من الحد المدعوم"
                }

                val idsBuffer = longBuffer(ids)
                val attentionBuffer = longBuffer(attention)
                val encoderInputs = linkedMapOf<String, OnnxTensor>()
                encoderInputs["image_features"] = imageFeatures
                OnnxTensor.createTensor(
                    env, idsBuffer, longArrayOf(1, ids.size.toLong())
                ).use { idsTensor ->
                    encoderInputs["input_ids"] = idsTensor
                    if ("attention_mask" in text.inputNames) {
                        OnnxTensor.createTensor(
                            env, attentionBuffer, longArrayOf(1, attention.size.toLong())
                        ).use { maskTensor ->
                            encoderInputs["attention_mask"] = maskTensor
                            text.run(encoderInputs).use { textOutput ->
                                val hidden = textOutput.get(0) as OnnxTensor
                                val generated = decodeCoordinates(env, decoder, hidden)
                                return toScreenPoint(generated, bitmap.width, bitmap.height, query)
                            }
                        }
                    } else {
                        text.run(encoderInputs).use { textOutput ->
                            val hidden = textOutput.get(0) as OnnxTensor
                            val generated = decodeCoordinates(env, decoder, hidden)
                            return toScreenPoint(generated, bitmap.width, bitmap.height, query)
                        }
                    }
                }
            }
        }
    }

    private fun decodeCoordinates(
        env: OrtEnvironment,
        decoder: OrtSession,
        encoderHiddenStates: OnnxTensor
    ): List<Long> {
        val generated = ArrayList<Long>(MAX_GENERATED_TOKENS)
        generated.add(BOS_TOKEN_ID)

        repeat(MAX_GENERATED_TOKENS) {
            val inputIds = LongArray(generated.size + 1)
            inputIds[0] = DECODER_START_TOKEN_ID
            generated.forEachIndexed { index, token -> inputIds[index + 1] = token }

            OnnxTensor.createTensor(
                env,
                longBuffer(inputIds),
                longArrayOf(1, inputIds.size.toLong())
            ).use { decoderIds ->
                decoder.run(
                    mapOf(
                        "decoder_input_ids" to decoderIds,
                        "encoder_hidden_states" to encoderHiddenStates
                    )
                ).use { output ->
                    val logits = output.get(0).value as Array<Array<FloatArray>>
                    val lastLogits = logits.firstOrNull()?.lastOrNull()
                        ?: error("مخرجات نموذج الرؤية فارغة")
                    var bestIndex = -1
                    var bestValue = Float.NEGATIVE_INFINITY
                    lastLogits.forEachIndexed { index, score ->
                        if (score.isFinite() && score > bestValue) {
                            bestValue = score
                            bestIndex = index
                        }
                    }
                    if (bestIndex < 0) error("تعذر فك نتائج نموذج الرؤية")
                    val nextToken = bestIndex.toLong()
                    if (nextToken == EOS_TOKEN_ID) return generated
                    generated.add(nextToken)
                }
            }
        }
        return generated
    }

    private fun toScreenPoint(
        generatedTokens: List<Long>,
        width: Int,
        height: Int,
        query: String
    ): ScreenGroundingPoint {
        val coordinates = generatedTokens.asSequence()
            .filter { it >= LOCATION_TOKEN_BASE }
            .take(2)
            .map { (it - LOCATION_TOKEN_BASE).toInt() }
            .toList()
        if (coordinates.size < 2) error("لم يتمكن النموذج من تحديد العنصر المطلوب")
        val xBin = coordinates[0]
        val yBin = coordinates[1]
        require(xBin in 0..999 && yBin in 0..999) {
            "إحداثيات نموذج الرؤية خارج النطاق"
        }
        val x = ((xBin + 0.5f) * width / 1000f).toInt().coerceIn(0, width - 1)
        val y = ((yBin + 0.5f) * height / 1000f).toInt().coerceIn(0, height - 1)
        return ScreenGroundingPoint(
            query = query,
            xPixels = x,
            yPixels = y,
            normalizedX = (x + 0.5f) / width,
            normalizedY = (y + 0.5f) / height,
            imageWidth = width,
            imageHeight = height
        )
    }

    private fun preprocessImage(bitmap: Bitmap): FloatBuffer {
        val resized = Bitmap.createScaledBitmap(bitmap, IMAGE_SIZE, IMAGE_SIZE, true)
        val pixels = IntArray(IMAGE_SIZE * IMAGE_SIZE)
        try {
            resized.getPixels(pixels, 0, IMAGE_SIZE, 0, 0, IMAGE_SIZE, IMAGE_SIZE)
        } finally {
            if (resized !== bitmap) resized.recycle()
        }

        val output = ByteBuffer.allocateDirect(
            IMAGE_SIZE * IMAGE_SIZE * CHANNELS * Float.SIZE_BYTES
        ).order(ByteOrder.nativeOrder()).asFloatBuffer()

        for (channel in 0 until CHANNELS) {
            for (pixel in pixels) {
                val component = when (channel) {
                    0 -> (pixel shr 16) and 0xFF
                    1 -> (pixel shr 8) and 0xFF
                    else -> pixel and 0xFF
                } / 255f
                output.put((component - IMAGE_MEAN[channel]) / IMAGE_STD[channel])
            }
        }
        output.rewind()
        return output
    }

    private fun longBuffer(values: LongArray) =
        ByteBuffer.allocateDirect(values.size * Long.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asLongBuffer()
            .apply { put(values); rewind() }

    override fun close() {
        initialized.set(false)
        tokenizer?.close()
        decoderSession?.close()
        textSession?.close()
        visionSession?.close()
        tokenizer = null
        decoderSession = null
        textSession = null
        visionSession = null
        environment = null
    }

    companion object {
        private const val IMAGE_SIZE = 768
        private const val CHANNELS = 3
        private const val DEFAULT_CPU_THREADS = 4
        private const val MAX_PROMPT_TOKENS = 256
        private const val MAX_GENERATED_TOKENS = 30
        private const val BOS_TOKEN_ID = 0L
        private const val DECODER_START_TOKEN_ID = 2L
        private const val EOS_TOKEN_ID = 2L
        private const val LOCATION_TOKEN_BASE = 50269L
        private val IMAGE_MEAN = floatArrayOf(0.48145466f, 0.4578275f, 0.40821073f)
        private val IMAGE_STD = floatArrayOf(0.26862954f, 0.26130258f, 0.27577711f)
    }
}

/**
 * A semantic point prediction only. It carries no confidence score and must never
 * be treated as authorization to execute a tap without fresh target validation.
 */
internal data class ScreenGroundingPoint(
    val query: String,
    val xPixels: Int,
    val yPixels: Int,
    val normalizedX: Float,
    val normalizedY: Float,
    val imageWidth: Int,
    val imageHeight: Int
) {
    val isValid: Boolean
        get() = query.isNotBlank() && imageWidth > 0 && imageHeight > 0 &&
            xPixels in 0 until imageWidth && yPixels in 0 until imageHeight &&
            normalizedX.isFinite() && normalizedY.isFinite() &&
            normalizedX in 0f..1f && normalizedY in 0f..1f
}
