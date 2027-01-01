package com.aperture.app.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aperture.app.camera.CameraController
import com.aperture.app.detection.DetectionEvent
import com.aperture.app.detection.DetectionMode
import com.aperture.app.ui.overlay.DetectionOverlay

/**
 * Full-screen camera composable.
 * Layers camera preview + detection overlay + control UI.
 */
@Composable
fun CameraScreen(
    viewModel: CameraViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isDetectionEnabled by viewModel.isDetectionEnabled.collectAsState()
    val detectionMode by viewModel.detectionMode.collectAsState()
    val detectionEvent by viewModel.detectionEvent.collectAsState()
    val hasPermission by viewModel.hasCameraPermission.collectAsState()

    // Camera permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.onPermissionGranted()
    }

    // Check permission on first composition
    LaunchedEffect(Unit) {
        viewModel.checkCameraPermission(context)
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Camera controller lifecycle
    val cameraController = remember { CameraController() }

    DisposableEffect(lifecycleOwner) {
        onDispose {
            cameraController.setAnalyzer(null)
            cameraController.release()
        }
    }

    // Bind analyzer when detection state changes
    LaunchedEffect(isDetectionEnabled, lifecycleOwner) {
        if (isDetectionEnabled) {
            cameraController.setAnalyzer(viewModel.getAnalyzer())
        } else {
            cameraController.setAnalyzer(null)
        }
    }

    if (!hasPermission) {
        // Permission not granted — show message
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Camera permission required.\nTap to grant.",
                color = Color.White,
                fontSize = 18.sp,
                modifier = Modifier.clickable {
                    permissionLauncher.launch(Manifest.permission.CAMERA)
                }
            )
        }
        return
    }

    // Main camera UI
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Camera preview
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).also { previewView ->
                    previewView.scaleType = PreviewView.ScaleType.FILL_CENTER
                    cameraController.startCamera(lifecycleOwner, previewView)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Detection overlay — tap toggles detection
        DetectionOverlay(
            detectionEvent = detectionEvent,
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    viewModel.toggleDetection()
                }
        )

        // Top controls
        DetectionControls(
            isEnabled = isDetectionEnabled,
            mode = detectionMode,
            onToggleMode = { viewModel.switchMode() },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 48.dp)
        )

        // Bottom indicator
        if (!isDetectionEnabled) {
            Text(
                text = "AI Detection OFF — Tap to enable",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 48.dp)
                    .background(
                        color = Color.Black.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun DetectionControls(
    isEnabled: Boolean,
    mode: DetectionMode,
    onToggleMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Mode badge
        val modeLabel = when (mode) {
            DetectionMode.OBJECT_DETECTION -> "Objects"
            DetectionMode.TEXT_RECOGNITION -> "Text OCR"
        }
        val modeColor = if (isEnabled) Color(0xFF00BCD4) else Color.Gray

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(modeColor.copy(alpha = 0.3f))
                .clickable(enabled = isEnabled) { onToggleMode() }
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = modeLabel,
                color = modeColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
