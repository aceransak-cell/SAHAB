package com.sahab.assistant

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.CipherOutputStream
import javax.crypto.CipherInputStream

/**
 * Encrypted local PDF intake. This stores the original PDF privately; it does not
 * claim text extraction or Gemini upload support.
 */
internal object KnowledgeNotebookPdfVault {
    data class SavedPdf(val id: String, val displayName: String, val sizeBytes: Long, val sha256: String)

    private const val MAX_PDF_BYTES = 12 * 1024 * 1024
    private const val MAGIC = "SAHABPDF1"

    fun import(context: Context, uri: Uri, displayName: String): SavedPdf? = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= MAX_PDF_BYTES) { "PDF too large" }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: error("Unable to open PDF")
        require(bytes.size >= 8 && bytes.copyOfRange(0, 5).toString(Charsets.US_ASCII) == "%PDF-") {
            "Invalid PDF signature"
        }
        val id = UUID.randomUUID().toString()
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, KnowledgeNotebookCrypto.getBinaryKey())
        val targetDir = File(context.filesDir, "knowledge-pdfs").apply { mkdirs() }
        val target = File(targetDir, "$id.bin")
        try {
            target.outputStream().use { raw ->
                raw.write(MAGIC.toByteArray(Charsets.US_ASCII))
                raw.write(cipher.iv.size)
                raw.write(cipher.iv)
                CipherOutputStream(raw, cipher).use { encrypted -> encrypted.write(bytes) }
            }
            SavedPdf(id, displayName.take(120), bytes.size.toLong(), digest)
        } catch (error: Exception) {
            target.delete()
            throw error
        }
    }.getOrNull()


    /**
     * Decrypts a previously imported PDF for a future, explicitly consented provider
     * upload. The returned bytes remain in memory and are bounded to MAX_PDF_BYTES.
     */
    fun readDecrypted(context: Context, id: String): ByteArray? = runCatching {
        require(id.matches(Regex("[a-f0-9-]{36}")))
        val source = File(File(context.filesDir, "knowledge-pdfs"), "$id.bin")
        require(source.isFile && source.length() <= MAX_PDF_BYTES + 64L)
        source.inputStream().use { raw ->
            val magic = ByteArray(MAGIC.length)
            var magicOffset = 0
            while (magicOffset < magic.size) {
                val count = raw.read(magic, magicOffset, magic.size - magicOffset)
                require(count > 0)
                magicOffset += count
            }
            require(magic.toString(Charsets.US_ASCII) == MAGIC)
            val ivLength = raw.read()
            require(ivLength in 12..16)
            val iv = ByteArray(ivLength)
            var offset = 0
            while (offset < iv.size) {
                val count = raw.read(iv, offset, iv.size - offset)
                require(count > 0)
                offset += count
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                KnowledgeNotebookCrypto.getBinaryKey(),
                javax.crypto.spec.GCMParameterSpec(128, iv)
            )
            CipherInputStream(raw, cipher).use { encrypted ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = encrypted.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_PDF_BYTES)
                    output.write(buffer, 0, count)
                }
                val bytes = output.toByteArray()
                require(bytes.size >= 8 && bytes.copyOfRange(0, 5).toString(Charsets.US_ASCII) == "%PDF-")
                bytes
            }
        }
    }.getOrNull()

    fun verify(context: Context, id: String, expectedSha256: String): Boolean {
        val bytes = readDecrypted(context, id) ?: return false
        val actual = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        return actual.equals(expectedSha256, ignoreCase = true)
    }

    fun delete(context: Context, id: String) {
        if (!id.matches(Regex("[a-f0-9-]{36}"))) return
        File(File(context.filesDir, "knowledge-pdfs"), "$id.bin").delete()
    }
}
