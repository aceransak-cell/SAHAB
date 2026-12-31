package com.sahab.assistant

data class OcrBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val isValid: Boolean get() = width > 0 && height > 0
}

data class OcrWord(
    val text: String,
    val bounds: OcrBounds,
    val confidence: Float
) {
    val hasUsableGeometry: Boolean get() = text.isNotBlank() && bounds.isValid
}

data class OcrResult(
    val text: String,
    val words: List<OcrWord>,
    val meanConfidence: Int,
    val failureMessage: String? = null,
    val imageWidth: Int = 0,
    val imageHeight: Int = 0
) {
    companion object {
        const val MAX_WORDS = 2_000
    }

}

data class OcrLine(
    val text: String,
    val bounds: OcrBounds,
    val confidence: Float
)

/**
 * Groups OCR words into deterministic lines using geometry and Unicode directionality.
 * Backend iterator order is ignored; Arabic lines are emitted right-to-left.
 */
object OcrLineGrouper {
    fun group(words: List<OcrWord>): List<OcrLine> =
        OcrReadingOrderPolicy.group(words)
}

/**
 * Ephemeral OCR result cache for the immediately following screen interaction.
 * It is process-memory-only, tied to one app/screen and expires quickly.
 */
object ScreenOcrMemory {
    data class Snapshot(
        val packageName: String,
        val screenSignature: String,
        val result: OcrResult,
        val capturedAtMillis: Long
    )

    private const val MAX_AGE_MILLIS = 30_000L
    @Volatile private var latest: Snapshot? = null

    @Synchronized
    fun record(
        packageName: String,
        screenSignature: String,
        result: OcrResult,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (packageName.isBlank() || screenSignature.isBlank()) {
            latest = null
            return
        }
        latest = Snapshot(packageName, screenSignature, result, nowMillis)
    }

    @Synchronized
    fun current(
        packageName: String,
        screenSignature: String,
        nowMillis: Long = System.currentTimeMillis()
    ): OcrResult? {
        val snapshot = latest ?: return null
        if (nowMillis < snapshot.capturedAtMillis ||
            nowMillis - snapshot.capturedAtMillis > MAX_AGE_MILLIS ||
            snapshot.packageName != packageName ||
            snapshot.screenSignature != screenSignature
        ) {
            latest = null
            return null
        }
        return snapshot.result
    }

    @Synchronized
    fun clear() {
        latest = null
    }
}
