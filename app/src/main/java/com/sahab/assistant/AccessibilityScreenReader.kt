package com.sahab.assistant

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.view.Display

/**
 * Reads the active screen through accessibility and performs privacy-masked OCR.
 */
internal class AccessibilityScreenReader(
    private val service: AccessibilityService
) {

    fun readCurrentScreen(): String {
        val root = service.rootInActiveWindow
            ?: return "لا أستطيع قراءة الشاشة الحالية. تأكد من تفعيل خدمة إمكانية الوصول."
        val snapshot = AccessibilityScreenSnapshotReader.capture(
            root = root,
            metrics = service.resources.displayMetrics
        )
        return if (snapshot.elements.isEmpty()) {
            "لم أجد عناصر مرئية يمكن قراءتها في الشاشة الحالية."
        } else {
            snapshot.toReadableText()
        }
    }

    fun readWithOcr(callback: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            callback(readCurrentScreen() + "\nميزة OCR تحتاج Android 11 أو أحدث.")
            return
        }

        val accessibilityText = readCurrentScreen()
        val capturedPackage = service.rootInActiveWindow?.packageName?.toString().orEmpty()
        val capturedSignature = ScreenFingerprint.create(service.rootInActiveWindow)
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
                            service.rootInActiveWindow,
                            service.resources.displayMetrics
                        )
                        ArabicOcrEngine.recognizeDetailed(service, bitmap) { ocrResult ->
                            ScreenOcrMemory.record(capturedPackage, capturedSignature, ocrResult)
                            callback(ScreenTextFusion.merge(accessibilityText, ocrResult.text))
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
}
