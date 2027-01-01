package com.aperture.app.camera

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.Executors

/**
 * Manages CameraX lifecycle: binds/unbinds preview and image analysis use cases.
 *
 * Detection can be toggled on/off by binding/unbinding the [ImageAnalysis] use case.
 */
class CameraController {

    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var preview: Preview? = null
    private var lifecycleOwner: LifecycleOwner? = null

    /** Binds the camera to a [PreviewView]. Call when camera permissions are granted. */
    fun startCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView
    ) {
        this.lifecycleOwner = lifecycleOwner
        val cameraProviderFuture = ProcessCameraProvider.getInstance(previewView.context)
        cameraProviderFuture.addListener({
            val provider = cameraProviderFuture.get()
            cameraProvider = provider
            bindPreview(provider, previewView)
        }, ContextCompat.getMainExecutor(previewView.context))
    }

    private fun bindPreview(
        provider: ProcessCameraProvider,
        previewView: PreviewView
    ) {
        provider.unbindAll()

        val cameraSelector = CameraSelector.Builder()
            .requireLensFacing(CameraSelector.LENS_FACING_BACK)
            .build()

        preview = Preview.Builder()
            .build()
            .also { it.setSurfaceProvider(previewView.surfaceProvider) }

        // Create image analysis but don't bind it yet — wait for setAnalyzer call
        imageAnalysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()

        provider.bindToLifecycle(
            lifecycleOwner!!,
            cameraSelector,
            preview,
            imageAnalysis
        )
    }

    /**
     * Sets the frame analyzer for object/text detection.
     * Pass `null` to remove the analyzer and stop processing frames.
     */
    fun setAnalyzer(analyzer: ImageAnalysis.Analyzer?) {
        if (analyzer != null) {
            imageAnalysis?.setAnalyzer(analysisExecutor, analyzer)
        } else {
            imageAnalysis?.clearAnalyzer()
        }
    }

    /** Releases all camera resources. */
    fun release() {
        cameraProvider?.unbindAll()
        analysisExecutor.shutdownNow()
        cameraProvider = null
        imageAnalysis = null
        preview = null
        lifecycleOwner = null
    }
}
