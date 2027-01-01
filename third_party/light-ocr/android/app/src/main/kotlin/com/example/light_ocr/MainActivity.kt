package com.example.light_ocr

import android.os.Bundle
import com.paddle.ocr.EngineConfig
import com.paddle.ocr.PaddleOCRConfig
import com.paddle.ocr.engine.OCREngine
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.util.concurrent.Executors

class MainActivity : FlutterActivity() {

    companion object {
        private const val CHANNEL = "light_ocr/paddle_ocr"
    }

    private var ocrEngine: OCREngine? = null
    private val executor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        // OpenCV's native library must be loaded before OCREngine
        // creates any org.opencv.core.Mat objects.
        System.loadLibrary("opencv_java4")

        super.onCreate(savedInstanceState)
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        MethodChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            CHANNEL
        ).setMethodCallHandler { call, result ->

            when (call.method) {

                "initialize" -> {
                    executor.execute {
                        try {
                            initializeOcr()

                            runOnUiThread {
                                result.success(
                                    mapOf(
                                        "success" to true,
                                        "coldLoadTimeMs" to (
                                            ocrEngine?.coldLoadTimeMs ?: 0L
                                        )
                                    )
                                )
                            }
                        } catch (e: Throwable) {
                            runOnUiThread {
                                result.error(
                                    "OCR_INIT_ERROR",
                                    e.message ?: "Failed to initialize OCR",
                                    e.stackTraceToString()
                                )
                            }
                        }
                    }
                }

                "recognize" -> {
                    val imageBytes =
                        call.argument<ByteArray>("image")

                    if (imageBytes == null || imageBytes.isEmpty()) {
                        result.error(
                            "INVALID_IMAGE",
                            "Image bytes are missing or empty.",
                            null
                        )
                        return@setMethodCallHandler
                    }

                    executor.execute {
                        try {
                            if (ocrEngine == null) {
                                initializeOcr()
                            }

                            val output = ocrEngine!!.run(imageBytes)

                            val fullText = output.results
                                .joinToString("\n") { it.text }

                            val response = mapOf(
                                "text" to fullText,
                                "lineCount" to output.lineCount,
                                "detectionTimeMs" to output.detectionTimeMs,
                                "recognitionTimeMs" to output.recognitionTimeMs,
                                "totalTimeMs" to output.totalTimeMs,
                                "coldLoadTimeMs" to output.coldLoadTimeMs
                            )

                            runOnUiThread {
                                result.success(response)
                            }

                        } catch (e: Throwable) {
                            runOnUiThread {
                                result.error(
                                    "OCR_ERROR",
                                    e.message ?: "OCR failed",
                                    e.stackTraceToString()
                                )
                            }
                        }
                    }
                }

                "release" -> {
                    executor.execute {
                        try {
                            ocrEngine?.release()
                            ocrEngine = null

                            runOnUiThread {
                                result.success(true)
                            }

                        } catch (e: Throwable) {
                            runOnUiThread {
                                result.error(
                                    "OCR_RELEASE_ERROR",
                                    e.message
                                        ?: "Failed to release OCR",
                                    null
                                )
                            }
                        }
                    }
                }

                else -> result.notImplemented()
            }
        }
    }

    private fun initializeOcr() {
        if (ocrEngine != null) {
            return
        }

        val paddleConfig = PaddleOCRConfig(
            recScoreThresh = 0.5f,
            recBatchSize = 1
        )

        val engineConfig = EngineConfig(
            numThreads = 4
        )

        ocrEngine = OCREngine(
            context = applicationContext,
            config = paddleConfig,
            engineConfig = engineConfig
        )
    }

    override fun onDestroy() {
        try {
            ocrEngine?.release()
        } catch (_: Throwable) {
        }

        ocrEngine = null
        executor.shutdown()

        super.onDestroy()
    }
}
