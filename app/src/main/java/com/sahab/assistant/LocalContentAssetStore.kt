package com.sahab.assistant

import android.content.Context
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** Explicitly invoked, bounded downloader for user-selected Wikimedia Commons images. */
internal object LocalContentAssetStore {
    private const val MAX_IMAGE_BYTES = 8_000_000L
    private const val MAX_TOTAL_BYTES = 40_000_000L
    private const val MAX_PIXELS = 40_000_000L

    data class Selection(val image: CommonsImageSearchAgent.LicensedImage, val sceneNumber: Int)
    data class DownloadResult(val records: List<ContentAssetRegistry.AssetRecord>, val files: List<File>, val totalBytes: Long)
    private data class Downloaded(val file: File, val extension: String, val created: Boolean)

    fun downloadAndRegister(context: Context, selections: List<Selection>): DownloadResult {
        require(selections.isNotEmpty() && selections.size <= 12) { "Select between 1 and 12 images" }
        require(validSceneMapping(selections.map { it.sceneNumber })) { "Each selected image must target a different valid scene" }
        val root = File(context.applicationContext.filesDir, "content-assets").canonicalFile
        if (!root.exists() && !root.mkdirs()) error("Cannot create private content asset directory")
        require(root.isDirectory) { "Content asset path is not a directory" }
        root.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".part") }.forEach { it.delete() }
        val existingBytes = root.listFiles().orEmpty().filter { it.isFile && !it.name.endsWith(".part") }.sumOf { it.length() }
        require(existingBytes <= MAX_TOTAL_BYTES) { "Local asset storage limit already reached" }
        val created = mutableListOf<File>()
        val records = mutableListOf<ContentAssetRegistry.AssetRecord>()
        try {
            selections.forEach { selection ->
                val record = ContentAssetRegistry.fromLicensedImage(selection.image, selection.sceneNumber)
                    ?: error("License validation failed for " + selection.image.title)
                val downloaded = downloadOne(record, root, existingBytes + created.sumOf { it.length() })
                if (downloaded.created) created += downloaded.file
                val registered = record.copy(localFileName = record.id + downloaded.extension)
                require(ContentAssetRegistry.validate(registered)) { "Downloaded asset metadata failed validation" }
                records += registered
            }
            val saved = ContentAssetRegistry.save(context, records)
            require(saved.saved) { "Could not persist downloaded asset metadata" }
            return DownloadResult(records, created.toList(), created.sumOf { it.length() })
        } catch (error: Exception) {
            created.forEach { it.delete() }
            throw error
        }
    }

    fun localFile(context: Context, record: ContentAssetRegistry.AssetRecord): File? {
        if (!ContentAssetRegistry.validate(record)) return null
        val name = record.localFileName ?: return null
        val root = File(context.applicationContext.filesDir, "content-assets").canonicalFile
        val file = File(root, name).canonicalFile
        if (file.parentFile != root || !file.isFile || file.length() !in 128L..MAX_IMAGE_BYTES) return null
        return file.takeIf { validHeader(it, name.substringAfterLast('.')) }
    }

    private fun downloadOne(record: ContentAssetRegistry.AssetRecord, root: File, alreadyUsedBytes: Long): Downloaded {
        require(isAllowedMediaUrl(record.assetUrl)) { "Image URL is outside the approved Wikimedia upload host" }
        val connection = URL(record.assetUrl).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 8_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("Accept", "image/jpeg,image/png,image/webp")
        connection.setRequestProperty("User-Agent", "SAHAB-Android/1.0 (licensed asset acquisition)")
        val temporary = File(root, record.id + ".part")
        try {
            require(connection.responseCode in 200..299) { "Image server returned HTTP " + connection.responseCode }
            val extension = when (connection.contentType?.substringBefore(';')?.trim()?.lowercase()) {
                "image/jpeg", "image/jpg" -> ".jpg"
                "image/png" -> ".png"
                "image/webp" -> ".webp"
                else -> error("Unsupported or missing image MIME type")
            }
            val destination = File(root, record.id + extension).canonicalFile
            require(destination.parentFile == root)
            if (destination.exists()) {
                require(validImage(destination)) { "Existing local asset is corrupt" }
                return Downloaded(destination, extension, false)
            }
            require(alreadyUsedBytes < MAX_TOTAL_BYTES) { "Local image storage limit reached" }
            require(connection.contentLengthLong <= MAX_IMAGE_BYTES) { "Image exceeds per-file size limit" }
            var written = 0L
            connection.inputStream.use { input ->
                FileOutputStream(temporary).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        written += count
                        require(written <= MAX_IMAGE_BYTES && alreadyUsedBytes + written <= MAX_TOTAL_BYTES) { "Image storage budget exceeded" }
                        output.write(buffer, 0, count)
                    }
                    output.fd.sync()
                }
            }
            require(written >= 128L && validImage(temporary)) { "Downloaded content is not a supported decodable image" }
            require(temporary.renameTo(destination)) { "Cannot finalize downloaded image" }
            return Downloaded(destination, extension, true)
        } finally {
            connection.disconnect()
            if (temporary.exists()) temporary.delete()
        }
    }

    internal fun validSceneMapping(sceneNumbers: List<Int>): Boolean =
        sceneNumbers.isNotEmpty() && sceneNumbers.size <= 12 &&
            sceneNumbers.all { it in 1..120 } && sceneNumbers.distinct().size == sceneNumbers.size

    internal fun isAllowedMediaUrl(value: String): Boolean = runCatching {
        val uri = URI(value)
        uri.scheme.equals("https", true) && uri.host.equals("upload.wikimedia.org", true) &&
            uri.userInfo == null && uri.port in listOf(-1, 443)
    }.getOrDefault(false)

    private fun validHeader(file: File, extension: String): Boolean = runCatching {
        FileInputStream(file).use { input ->
            val header = ByteArray(12)
            if (input.read(header) < 12) return false
            when (extension) {
                "jpg" -> (header[0].toInt() and 0xff) == 0xff &&
                    (header[1].toInt() and 0xff) == 0xd8 && (header[2].toInt() and 0xff) == 0xff
                "png" -> (header[0].toInt() and 0xff) == 0x89 &&
                    header[1] == 0x50.toByte() && header[2] == 0x4e.toByte() &&
                    header[3] == 0x47.toByte() && header[4] == 0x0d.toByte() &&
                    header[5] == 0x0a.toByte() && header[6] == 0x1a.toByte() &&
                    header[7] == 0x0a.toByte()
                "webp" -> String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                    String(header, 8, 4, Charsets.US_ASCII) == "WEBP"
                else -> false
            }
        }
    }.getOrDefault(false)

    private fun validImage(file: File): Boolean {
        if (!file.isFile || file.length() !in 128L..MAX_IMAGE_BYTES) return false
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        val width = options.outWidth.toLong()
        val height = options.outHeight.toLong()
        return width in 1..20_000 && height in 1..20_000 && width * height <= MAX_PIXELS &&
            options.outMimeType in setOf("image/jpeg", "image/png", "image/webp")
    }
}
