package com.sahab.assistant

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/**
 * Owns temporary-file and URI handling for question-image input.
 * Activity-result routing and user feedback remain in MainActivity.
 */
internal object QuestionImageInput {

    data class CameraCapture(val file: File, val intent: Intent)

    fun createCameraCapture(context: Context): CameraCapture {
        val directory = File(context.cacheDir, "camera").apply { mkdirs() }
        val image = File.createTempFile("sahab_capture_", ".jpg", directory)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            image
        )
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, uri)
            clipData = ClipData.newUri(context.contentResolver, "SAHAB camera image", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        return CameraCapture(image, intent)
    }

    fun importSelectedImage(context: Context, source: Uri): File {
        val directory = File(context.cacheDir, "camera").apply { mkdirs() }
        val image = File.createTempFile("sahab_import_", ".img", directory)
        try {
            val input = context.contentResolver.openInputStream(source)
                ?: error("تعذر قراءة الصورة المختارة")
            input.use { stream ->
                image.outputStream().use { output -> stream.copyTo(output) }
            }
            if (image.length() == 0L) error("الملف المختار فارغ")
            return image
        } catch (error: Exception) {
            image.delete()
            throw error
        }
    }
}
