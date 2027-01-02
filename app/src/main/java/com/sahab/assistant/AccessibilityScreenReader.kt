package com.sahab.assistant

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.os.Build
import android.view.Display

/**
 * Reads the active screen through accessibility and privacy-masked OCR.
 * The optional NAV_001 model is invoked only when Accessibility lacks a
 * semantic Back/Return target and a verified small model is installed.
 */
internal class AccessibilityScreenReader(
    private val service: SahabAccessibilityService
) {

    fun readCurrentScreen(): String {
        val snapshot = AccessibilityScreenSnapshotReader.capture(service)
        NavigationKnowledgeStore.enqueueFieldObservations(service, snapshot)
        return readableSnapshot(snapshot)
    }

    fun readWithOcr(
        callback: (String) -> Unit,
        recordFieldObservations: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            callback(readCurrentScreen() + "\nميزة OCR تحتاج Android 11 أو أحدث.")
            return
        }

        val snapshot = AccessibilityScreenSnapshotReader.capture(service)
        if (recordFieldObservations) {
            NavigationKnowledgeStore.enqueueFieldObservations(service, snapshot)
        }
        val accessibilityText = readableSnapshot(snapshot)
        val capturedPackage = snapshot.packageName
        val capturedSignature = ScreenFingerprint.create(service.currentApplicationRoot())
        val needsBackVisualEvidence = snapshot.elements.none { element ->
            listOf(element.label, element.hint, element.stateDescription, element.resourceId)
                .any { value ->
                    val normalized = value.lowercase()
                    "back" in normalized || "navigate_up" in normalized ||
                        "رجوع" in normalized || "عودة" in normalized || "назад" in normalized
                }
        }

        try {
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                service.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        val hardwareBuffer = screenshot.hardwareBuffer
                        val bitmap = try {
                            Bitmap.wrapHardwareBuffer(hardwareBuffer, screenshot.colorSpace)
                                ?.copy(Bitmap.Config.ARGB_8888, true)
                        } finally {
                            hardwareBuffer.close()
                        }
                        if (bitmap == null) {
                            callback(accessibilityText + "\nتعذر تحويل لقطة الشاشة إلى صورة.")
                            return
                        }

                        val applicationRoot = service.currentApplicationRoot()
                        AccessibilitySensitiveRegionRedactor.redact(
                            bitmap,
                            applicationRoot,
                            service.resources.displayMetrics
                        )

                        val hasUnlabeledInteractiveControls = snapshot.elements.any { element ->
                            element.visible && element.enabled && !element.password &&
                                (element.clickable || element.longClickable) &&
                                element.label.isBlank() && element.hint.isBlank() &&
                                element.stateDescription.isBlank() && element.customActions.isEmpty()
                        }
                        // Cloud vision is opt-in and only runs when the local semantic map
                        // contains an interactive control with no useful label or app action.
                        // The copied image is already password/verification-code redacted.
                        val cloudVisionBitmap = if (
                            hasUnlabeledInteractiveControls &&
                            ScreenVisionPreferences.isCloudAnalysisEnabled(service) &&
                            GeminiApiKeyVault.isConfigured(service)
                        ) {
                            runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
                        } else null

                        // Keep the full-screen image for visual candidate classification,
                        // but run OCR only on the application window bounds. This prevents
                        // keyboard keys and unrelated system overlays from polluting text.
                        val classifierBitmap = if (
                            needsBackVisualEvidence && ScreenOnnxUiClassifier.isModelInstalled(service)
                        ) {
                            runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
                        } else null
                        val ocrCapture = cropToApplicationWindow(
                            bitmap,
                            applicationRoot,
                            snapshot.screenWidth,
                            snapshot.screenHeight
                        )
                        if (ocrCapture.bitmap !== bitmap && !bitmap.isRecycled) bitmap.recycle()

                        ScreenOcrEngine.recognize(service, ocrCapture.bitmap) { rawOcrResult ->
                            val ocrResult = restoreScreenCoordinates(rawOcrResult, ocrCapture)
                            ScreenOcrMemory.record(capturedPackage, capturedSignature, ocrResult)
                            val baseText = ScreenTextFusion.merge(accessibilityText, ocrResult.text)
                            val ocrAlreadyNamesBack = listOf("back", "رجوع", "عودة", "назад")
                                .any { token -> ocrResult.text.contains(token, ignoreCase = true) }
                            if (classifierBitmap == null || ocrAlreadyNamesBack) {
                                classifierBitmap?.let { if (!it.isRecycled) it.recycle() }
                                publishWithCloudVision(baseText, accessibilityText, ocrResult.text, cloudVisionBitmap, snapshot, capturedSignature, callback)
                                return@recognize
                            }

                            ScreenOnnxUiClassifier.classifyAsync(service, classifierBitmap, snapshot) { classification ->
                                if (!classifierBitmap.isRecycled) classifierBitmap.recycle()
                                if (!classification.available || classification.candidates.isEmpty()) {
                                    publishWithCloudVision(baseText, accessibilityText, ocrResult.text, cloudVisionBitmap, snapshot, capturedSignature, callback)
                                    return@classifyAsync
                                }

                                val geometry = ScreenImageGeometry(
                                    imageWidth = ocrResult.imageWidth,
                                    imageHeight = ocrResult.imageHeight,
                                    displayWidth = snapshot.screenWidth,
                                    displayHeight = snapshot.screenHeight
                                )
                                val regions = ScreenPerceptionFusion.fuse(
                                    snapshot = snapshot,
                                    ocr = ocrResult,
                                    visualCandidates = classification.candidates,
                                    geometry = geometry
                                )
                                val visualNotes = regions.asSequence()
                                    .filter { ScreenPerceptionSource.VISUAL_MODEL in it.evidence }
                                    .filter { it.role != ScreenVisualRole.UNKNOWN && it.caption.isNotBlank() }
                                    .map { region ->
                                        val verification = if (region.safeForAccessibilityAction) {
                                            "مطابق لعنصر تفاعلي في Accessibility"
                                        } else {
                                            "اقتراح بصري غير مخوّل بالنقر"
                                        }
                                        "${region.role}: ${region.caption}؛ $verification"
                                    }
                                    .distinct()
                                    .take(5)
                                    .toList()
                                val locallyEnriched = if (visualNotes.isEmpty()) {
                                    baseText
                                } else {
                                    baseText + "\nمؤشرات بصرية إضافية:\n" +
                                        visualNotes.joinToString("\n")
                                }
                                publishWithCloudVision(
                                    locallyEnriched,
                                    accessibilityText,
                                    ocrResult.text,
                                    cloudVisionBitmap,
                                    snapshot,
                                    capturedSignature,
                                    callback
                                )
                            }
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        callback(
                            accessibilityText +
                                "\nتعذر التقاط الشاشة لتحليل OCR (رمز $errorCode)."
                        )
                    }
                }
            )
        } catch (error: Exception) {
            callback(
                accessibilityText +
                    "\nتعذر بدء التقاط الشاشة: ${error.message ?: "خطأ غير معروف"}"
            )
        }
    }


    private fun publishWithCloudVision(
        baseText: String,
        accessibilityMap: String,
        ocrText: String,
        screenshot: Bitmap?,
        snapshot: ScreenSemanticSnapshot,
        screenSignature: String,
        callback: (String) -> Unit
    ) {
        if (screenshot == null) {
            callback(baseText)
            return
        }
        GeminiScreenVisionClient.analyze(
            service,
            screenshot,
            accessibilityMap,
            ocrText
        ) { outcome ->
            val screenshotWidth = screenshot.width
            val screenshotHeight = screenshot.height
            if (!screenshot.isRecycled) screenshot.recycle()
            if (outcome is GeminiScreenVisionClient.Outcome.Success && outcome.controls.isNotEmpty()) {
                val currentRoot = service.currentApplicationRoot()
                val currentPackage = currentRoot?.packageName?.toString().orEmpty()
                val currentSignature = ScreenFingerprint.create(currentRoot)
                if (currentPackage == snapshot.packageName && currentSignature == screenSignature) {
                    ScreenVisionMemory.remember(snapshot, screenSignature, outcome.controls, screenshotWidth, screenshotHeight)
                }
            }
            val extra = when (outcome) {
                is GeminiScreenVisionClient.Outcome.Success -> {
                    val learnedCount = outcome.controls.count { it.confidence >= 0.88f }
                    "تحليل بصري متعدد الوسائط للأزرار غير المسماة:\n" +
                        outcome.explanation +
                        if (learnedCount > 0) "\nتم ربط $learnedCount وصفاً بعناصر Accessibility حية لهذه الشاشة فقط." else
                            "\nلم تتوفر مطابقة هندسية فريدة تسمح بتعلم أسماء قابلة للاستخدام."
                }
                is GeminiScreenVisionClient.Outcome.Failure ->
                    "تعذر إكمال التحليل البصري الإضافي: ${outcome.message}"
            }
            callback(baseText + "\n" + extra)
        }
    }

    private data class OcrBitmapCapture(
        val bitmap: Bitmap,
        val offsetX: Int,
        val offsetY: Int,
        val sourceWidth: Int,
        val sourceHeight: Int
    )

    private fun cropToApplicationWindow(
        source: Bitmap,
        root: AccessibilityNodeInfo?,
        screenWidth: Int,
        screenHeight: Int
    ): OcrBitmapCapture {
        val full = OcrBitmapCapture(source, 0, 0, source.width, source.height)
        if (root == null || screenWidth <= 0 || screenHeight <= 0 ||
            source.width <= 0 || source.height <= 0
        ) return full

        val bounds = Rect()
        runCatching { root.getBoundsInScreen(bounds) }.getOrElse { return full }
        if (bounds.isEmpty) return full

        val scaleX = source.width.toFloat() / screenWidth
        val scaleY = source.height.toFloat() / screenHeight
        val left = (bounds.left * scaleX).toInt().coerceIn(0, source.width)
        val top = (bounds.top * scaleY).toInt().coerceIn(0, source.height)
        val right = (bounds.right * scaleX).toInt().coerceIn(left, source.width)
        val bottom = (bounds.bottom * scaleY).toInt().coerceIn(top, source.height)
        if (right <= left || bottom <= top ||
            (left == 0 && top == 0 && right == source.width && bottom == source.height)
        ) return full

        val cropped = runCatching {
            Bitmap.createBitmap(source, left, top, right - left, bottom - top)
        }.getOrNull() ?: return full
        return OcrBitmapCapture(cropped, left, top, source.width, source.height)
    }

    private fun restoreScreenCoordinates(
        result: OcrResult,
        capture: OcrBitmapCapture
    ): OcrResult {
        if (capture.offsetX == 0 && capture.offsetY == 0 &&
            result.imageWidth == capture.sourceWidth &&
            result.imageHeight == capture.sourceHeight
        ) return result

        val words = result.words.map { word ->
            word.copy(
                bounds = OcrBounds(
                    left = word.bounds.left + capture.offsetX,
                    top = word.bounds.top + capture.offsetY,
                    right = word.bounds.right + capture.offsetX,
                    bottom = word.bounds.bottom + capture.offsetY
                )
            )
        }
        return result.copy(
            words = words,
            imageWidth = capture.sourceWidth,
            imageHeight = capture.sourceHeight
        )
    }

    private fun readableSnapshot(snapshot: ScreenSemanticSnapshot): String {
        if (snapshot.packageName.isBlank() && snapshot.elements.isEmpty()) {
            return "خدمة إمكانية الوصول متصلة، لكن Android لم يوفّر نافذة تطبيق قابلة للقراءة الآن. افتح التطبيق المطلوب، وأغلق لوحة المفاتيح أو نافذة النظام إن كانت ظاهرة، ثم أعد القراءة."
        }
        return if (snapshot.elements.isEmpty()) {
            "لم أجد عناصر مرئية يمكن قراءتها في الشاشة الحالية."
        } else {
            snapshot.toReadableText()
        }
    }
}
