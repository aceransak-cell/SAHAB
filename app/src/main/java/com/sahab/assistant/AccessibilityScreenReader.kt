package com.sahab.assistant

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.view.Display

/**
 * Reads the active screen through accessibility and privacy-masked OCR.
 * The optional NAV_001 model is invoked only when Accessibility lacks a
 * semantic Back/Return target and a verified small model is installed.
 */
internal class AccessibilityScreenReader(
    private val service: AccessibilityService
) {

    fun readCurrentScreen(): String = readableSnapshot(
        AccessibilityScreenSnapshotReader.capture(service)
    )

    fun readWithOcr(callback: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            callback(readCurrentScreen() + "\nميزة OCR تحتاج Android 11 أو أحدث.")
            return
        }

        val snapshot = AccessibilityScreenSnapshotReader.capture(service)
        val accessibilityText = readableSnapshot(snapshot)
        val capturedPackage = snapshot.packageName
        val capturedSignature = ScreenFingerprint.create((service as? SahabAccessibilityService)?.currentApplicationRoot())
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

                        AccessibilitySensitiveRegionRedactor.redact(
                            bitmap,
                            (service as? SahabAccessibilityService)?.currentApplicationRoot(),
                            service.resources.displayMetrics
                        )

                        val classifierBitmap = if (
                            needsBackVisualEvidence && ScreenOnnxUiClassifier.isModelInstalled(service)
                        ) {
                            runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
                        } else null

                        ScreenOcrEngine.recognize(service, bitmap) { ocrResult ->
                            ScreenOcrMemory.record(capturedPackage, capturedSignature, ocrResult)
                            val baseText = ScreenTextFusion.merge(accessibilityText, ocrResult.text)
                            val ocrAlreadyNamesBack = listOf("back", "رجوع", "عودة", "назад")
                                .any { token -> ocrResult.text.contains(token, ignoreCase = true) }
                            if (classifierBitmap == null || ocrAlreadyNamesBack) {
                                classifierBitmap?.let { if (!it.isRecycled) it.recycle() }
                                callback(baseText)
                                return@recognize
                            }

                            ScreenOnnxUiClassifier.classifyAsync(service, classifierBitmap, snapshot) { classification ->
                                if (!classifierBitmap.isRecycled) classifierBitmap.recycle()
                                if (!classification.available || classification.candidates.isEmpty()) {
                                    callback(baseText)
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
                                if (visualNotes.isEmpty()) {
                                    callback(baseText)
                                } else {
                                    callback(
                                        baseText + "\nمؤشرات بصرية إضافية:\n" +
                                            visualNotes.joinToString("\n")
                                    )
                                }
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
