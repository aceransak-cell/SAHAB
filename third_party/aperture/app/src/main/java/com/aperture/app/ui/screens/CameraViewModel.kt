package com.aperture.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import com.aperture.app.detection.DetectionEvent
import com.aperture.app.detection.DetectionMode
import com.aperture.app.detection.ObjectDetectionEngine
import com.aperture.app.detection.TextRecognitionEngine
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class CameraViewModel : ViewModel() {

    private val _isDetectionEnabled = MutableStateFlow(true)
    val isDetectionEnabled: StateFlow<Boolean> = _isDetectionEnabled.asStateFlow()

    private val _detectionMode = MutableStateFlow(DetectionMode.OBJECT_DETECTION)
    val detectionMode: StateFlow<DetectionMode> = _detectionMode.asStateFlow()

    private val _detectionEvent = MutableStateFlow<DetectionEvent>(DetectionEvent.None)
    val detectionEvent: StateFlow<DetectionEvent> = _detectionEvent.asStateFlow()

    private val _hasCameraPermission = MutableStateFlow(false)
    val hasCameraPermission: StateFlow<Boolean> = _hasCameraPermission.asStateFlow()

    private val objectDetectionEngine = ObjectDetectionEngine()
    private val textRecognitionEngine = TextRecognitionEngine()

    fun checkCameraPermission(context: android.content.Context) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        _hasCameraPermission.value = granted
    }

    fun onPermissionGranted() {
        _hasCameraPermission.value = true
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    /** Posts detection results to the Main thread without blocking the analysis thread. */
    private fun postEvent(event: DetectionEvent) {
        mainHandler.post { _detectionEvent.value = event }
    }

    private val frameAnalyzer = ImageAnalysis.Analyzer { imageProxy ->
        val mode = _detectionMode.value
        if (!_isDetectionEnabled.value) {
            imageProxy.close()
            return@Analyzer
        }

        val imgW = imageProxy.width
        val imgH = imageProxy.height
        val rotation = imageProxy.imageInfo.rotationDegrees

        when (mode) {
            DetectionMode.OBJECT_DETECTION -> {
                objectDetectionEngine.analyze(imageProxy) { results ->
                    postEvent(DetectionEvent.Object(results, imgW, imgH, rotation))
                }
            }
            DetectionMode.TEXT_RECOGNITION -> {
                textRecognitionEngine.analyze(imageProxy) { results ->
                    postEvent(DetectionEvent.Text(results, imgW, imgH, rotation))
                }
            }
        }
    }

    fun getAnalyzer(): ImageAnalysis.Analyzer = frameAnalyzer

    fun toggleDetection() {
        _isDetectionEnabled.value = !_isDetectionEnabled.value
        if (!_isDetectionEnabled.value) {
            _detectionEvent.value = DetectionEvent.None
        }
    }

    fun switchMode() {
        _detectionMode.value = when (_detectionMode.value) {
            DetectionMode.OBJECT_DETECTION -> DetectionMode.TEXT_RECOGNITION
            DetectionMode.TEXT_RECOGNITION -> DetectionMode.OBJECT_DETECTION
        }
        _detectionEvent.value = DetectionEvent.None
    }

    override fun onCleared() {
        super.onCleared()
        objectDetectionEngine.stop()
        textRecognitionEngine.stop()
    }
}
