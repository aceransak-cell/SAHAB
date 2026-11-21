package com.sahab.assistant

import android.app.Activity
import android.content.Intent
import android.view.View
import java.io.File

/**
 * Owns the camera/document-picker lifecycle for question-image OCR.
 * MainActivity remains responsible for Android lifecycle dispatch and UI state.
 */
internal class QuestionImageActivityCoordinator(
    private val activity: Activity,
    private val cameraRequestCode: Int,
    private val pickerRequestCode: Int,
    private val onStatus: (String) -> Unit,
    private val onTranscript: (String) -> Unit
) {
    private var pendingCameraFile: File? = null

    fun handleLaunchAction(action: String?): Boolean = when (action) {
        MainActivity.ACTION_CAPTURE_QUESTION_PAGE -> {
            captureTextImage()
            true
        }
        MainActivity.ACTION_PICK_QUESTION_IMAGE -> {
            pickQuestionImage()
            true
        }
        else -> false
    }

    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (activity.isFinishing || activity.isDestroyed) return false
        return when (requestCode) {
            pickerRequestCode -> {
                handlePickedImage(resultCode, data)
                true
            }
            cameraRequestCode -> {
                handleCapturedImage(resultCode)
                true
            }
            else -> false
        }
    }

    fun onDestroy(finishing: Boolean) {
        if (finishing) pendingCameraFile?.let { if (it.exists()) it.delete() }
        pendingCameraFile = null
    }

    private fun captureTextImage() {
        try {
            val capture = QuestionImageInput.createCameraCapture(activity)
            val image = capture.file
            pendingCameraFile = image
            if (capture.intent.resolveActivity(activity.packageManager) == null) {
                image.delete()
                pendingCameraFile = null
                onStatus("لا يوجد تطبيق كاميرا متاح.")
                return
            }
            activity.startActivityForResult(capture.intent, cameraRequestCode)
            onStatus("التقط الصورة؛ سيحلل سحاب النص محلياً.")
        } catch (error: Exception) {
            pendingCameraFile?.delete()
            pendingCameraFile = null
            onStatus("تعذر فتح الكاميرا: ${error.message ?: "خطأ"}")
        }
    }

    private fun pickQuestionImage() {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            activity.startActivityForResult(picker, pickerRequestCode)
            onStatus("اختر الصورة أو لقطة الشاشة التي التقطتها.")
        } catch (error: Exception) {
            onStatus("تعذر فتح معرض الصور: ${error.message ?: "خطأ غير معروف"}")
        }
    }

    private fun handlePickedImage(resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK || data?.data == null) {
            onStatus("لم يتم اختيار صورة.")
            return
        }
        try {
            processQuestionImage(QuestionImageInput.importSelectedImage(activity, data.data!!))
        } catch (error: Exception) {
            onStatus("تعذر استيراد الصورة: ${error.message ?: "خطأ"}")
        }
    }

    private fun handleCapturedImage(resultCode: Int) {
        val image = pendingCameraFile
        pendingCameraFile = null
        if (resultCode != Activity.RESULT_OK || image == null || !image.exists() || image.length() == 0L) {
            image?.delete()
            onStatus("تم إلغاء التصوير أو لم تُحفظ الصورة.")
            return
        }
        processQuestionImage(image)
    }

    private fun processQuestionImage(image: File) {
        QuestionImageOcrWorkflow(
            activity = activity,
            handler = android.os.Handler(activity.mainLooper),
            onStatus = { message ->
                if (!activity.isFinishing && !activity.isDestroyed) onStatus(message)
            },
            onTranscript = { text ->
                if (!activity.isFinishing && !activity.isDestroyed) onTranscript(text)
            }
        ).process(image)
    }
}
