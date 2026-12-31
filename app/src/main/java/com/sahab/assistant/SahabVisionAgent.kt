package com.sahab.assistant

import android.content.Context
import android.graphics.Bitmap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Read-only live-screen vision adapter. It composes SAHAB's existing Accessibility,
 * OCR and optional NAV_001 ONNX components; no agent output is allowed to trigger
 * a click, gesture, text edit or other Android action.
 */
internal class SahabVisionAgent(context: Context) : SahabAgent {
    private val appContext = context.applicationContext

    override val id: SahabAgentId = SahabAgentId.VISION

    override fun supports(kind: SahabAgentTaskKind): Boolean =
        kind == SahabAgentTaskKind.SCREEN_UNDERSTANDING

    override fun describe(task: SahabAgentTask): SahabAgentResult =
        if (!SahabAccessibilityService.isEnabled()) {
            SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "فعّل خدمة إمكانية الوصول في سحاب، ثم اطلب تحليل الشاشة الحالية."
            )
        } else {
            SahabAgentResult(
                id, SahabAgentOutcome.COMPLETED,
                "سيحلل الوكيل الشاشة الأمامية الحالية من خلال شجرة Accessibility وOCR محلي، ويستخدم مصنف ONNX الاختياري إذا كان نموذج NAV_001 مثبتاً. لن ينفذ أي إجراء."
            )
        }

    override fun execute(
        task: SahabAgentTask,
        context: SahabAgentExecutionContext
    ): SahabAgentResult {
        context.ensureActive()
        if (!SahabAccessibilityService.isEnabled()) {
            return SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "خدمة إمكانية الوصول غير متاحة. فعّلها ثم أعد طلب تحليل الشاشة."
            )
        }

        val beforeGeneration = SahabAccessibilityService.currentInteractionGeneration()
        if (beforeGeneration < 0L) return unavailable()
        val snapshot = SahabAccessibilityService.captureCurrentSemanticSnapshot()
            ?: return SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "لا توجد نافذة تطبيق أمامية قابلة للقراءة حالياً."
            )
        val expectedPackage = task.target?.trim()?.takeIf { it.isNotBlank() }
        if (!SahabVisionAgentPolicy.targetMatches(expectedPackage, snapshot.packageName)) {
            return SahabAgentResult(
                id, SahabAgentOutcome.BLOCKED,
                "التطبيق الأمامي الحالي لا يطابق الحزمة المطلوبة. لم أقرأ محتوى تطبيق آخر."
            )
        }

        context.ensureActive()
        val bitmap = captureScreenshot(context)
        val capturedImageWidth = bitmap?.width ?: snapshot.screenWidth
        val capturedImageHeight = bitmap?.height ?: snapshot.screenHeight
        var bitmapOwnershipTransferred = false
        try {
            context.ensureActive()
            val afterGeneration = SahabAccessibilityService.currentInteractionGeneration()
            if (!SahabVisionAgentPolicy.sameGeneration(beforeGeneration, afterGeneration)) {
                return SahabAgentResult(
                    id, SahabAgentOutcome.BLOCKED,
                    "تغيرت الشاشة أثناء الالتقاط؛ أعد الطلب للحصول على لقطة متزامنة وحديثة."
                )
            }

            var ocrFrame: ScreenOcrFrame? = null
            var modelCandidates: List<ScreenVisualCandidate> = emptyList()
            var modelStatus = "مصنف NAV_001 غير مثبت؛ لم تُجرَ مطابقة بصرية للنموذج."
            if (bitmap != null) {
                context.ensureActive()
                if (ScreenOnnxUiClassifier.isModelInstalled(appContext)) {
                    val classification = ScreenOnnxUiClassifier.classify(appContext, bitmap, snapshot)
                    modelCandidates = classification.candidates
                    modelStatus = if (classification.available) {
                        "مصنف NAV_001 المحلي متاح؛ المرشحات: ${modelCandidates.size}."
                    } else {
                        classification.failureMessage ?: "تعذر تشغيل مصنف NAV_001."
                    }
                }
                context.ensureActive()
                bitmapOwnershipTransferred = true
                val ocrIdentity = ScreenOcrFrameIdentity(
                    packageName = snapshot.packageName,
                    capturedAtMillis = snapshot.capturedAtMillis,
                    interactionGeneration = beforeGeneration,
                    windowIds = snapshot.windows.map { it.id }.distinct().sorted(),
                    imageWidth = capturedImageWidth,
                    imageHeight = capturedImageHeight
                )
                ocrFrame = recognizeWithBoundedWait(bitmap, context, ocrIdentity)
            }

            context.ensureActive()
            val finalGeneration = SahabAccessibilityService.currentInteractionGeneration()
            if (!SahabVisionAgentPolicy.sameGeneration(beforeGeneration, finalGeneration)) {
                return SahabAgentResult(
                    id, SahabAgentOutcome.BLOCKED,
                    "تغيرت الشاشة أثناء التحليل؛ لم أعرض نتيجة مبنية على لقطة قديمة."
                )
            }
            val geometry = ScreenImageGeometry(
                imageWidth = capturedImageWidth,
                imageHeight = capturedImageHeight,
                displayWidth = snapshot.screenWidth,
                displayHeight = snapshot.screenHeight
            )
            val regions = ScreenPerceptionFusion.fuse(
                snapshot = snapshot,
                ocrFrame = ocrFrame,
                interactionGeneration = beforeGeneration,
                visualCandidates = modelCandidates,
                geometry = geometry
            )
            val readable = snapshot.toReadableText(maxElements = 100).take(MAX_SNAPSHOT_CHARS)
            val acceptedOcr = ScreenOcrFramePolicy.validatedResult(
                frame = ocrFrame,
                snapshot = snapshot,
                expectedInteractionGeneration = beforeGeneration,
                geometry = geometry
            )
            val ocrText = acceptedOcr?.text?.trim()?.take(MAX_OCR_CHARS).orEmpty()
            val summary = buildString {
                append("تحليل الشاشة المحلية\n")
                append("التطبيق: ").append(snapshot.packageName).append('\n')
                append("النافذة: ").append(snapshot.windowClass).append('\n')
                append("وقت الالتقاط: ").append(snapshot.capturedAtMillis).append('\n')
                append("العناصر الدلالية: ").append(snapshot.elements.size).append('\n')
                append("المناطق المدمجة: ").append(regions.size).append('\n')
                append(modelStatus).append('\n')
                append("OCR: ").append(
                    when {
                        bitmap == null -> "غير متاح على هذا الجهاز أو تعذر التقاط الشاشة."
                        acceptedOcr == null -> "لم تكتمل عملية OCR ضمن المهلة أو لم تتطابق هوية اللقطة."
                        else -> "ثقة متوسطة ${acceptedOcr.meanConfidence}%."
                    }
                ).append("\n\n")
                if (ocrText.isNotBlank()) {
                    append("النص المرئي المستخرج:\n").append(ocrText).append("\n\n")
                }
                append("خريطة Accessibility:\n").append(readable)
                if (snapshot.truncated) append("\n\nتنبيه: خريطة العناصر بلغت حد الالتقاط.")
            }.take(MAX_RESULT_CHARS)

            return SahabAgentResult(
                agentId = id,
                outcome = SahabAgentOutcome.COMPLETED,
                summary = summary,
                evidence = listOf(
                    SahabAgentEvidence(
                        sourceId = "live-screen-${snapshot.capturedAtMillis}",
                        observedAtMillis = snapshot.capturedAtMillis,
                        description = "ملاحظة مؤقتة من الشاشة الأمامية للحزمة ${snapshot.packageName}؛ لا تحتوي على رابط خارجي."
                    )
                ),
                nextAction = "يمكنك طلب شرح عنصر محدد أو قراءة النص الظاهر. لا تُنفّذ الأفعال اعتماداً على هذا التحليل وحده."
            )
        } finally {
            if (!bitmapOwnershipTransferred && bitmap != null && !bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun captureScreenshot(context: SahabAgentExecutionContext): Bitmap? {
        val latch = CountDownLatch(1)
        val result = AtomicReference<Bitmap?>()
        val lock = Any()
        var waitExpired = false
        val accepted = SahabAccessibilityService.captureCurrentScreenBitmap { bitmap ->
            synchronized(lock) {
                if (waitExpired) bitmap?.recycle() else result.set(bitmap)
                latch.countDown()
            }
        }
        if (!accepted) return null
        val completed = try {
            await(latch, CAPTURE_TIMEOUT_MS, context)
        } catch (error: Exception) {
            synchronized(lock) {
                waitExpired = true
                result.getAndSet(null)?.recycle()
            }
            throw error
        }
        if (!completed) {
            synchronized(lock) {
                waitExpired = true
                result.getAndSet(null)?.recycle()
            }
            return null
        }
        return result.get()
    }

    private fun recognizeWithBoundedWait(
        bitmap: Bitmap,
        context: SahabAgentExecutionContext,
        identity: ScreenOcrFrameIdentity
    ): ScreenOcrFrame? {
        val latch = CountDownLatch(1)
        val result = AtomicReference<OcrResult?>()
        val lock = Any()
        var callbackCompleted = false
        var releaseRequested = false
        try {
            ScreenOcrEngine.recognize(appContext, bitmap) { value ->
                synchronized(lock) {
                    result.set(value)
                    callbackCompleted = true
                    if (releaseRequested && !bitmap.isRecycled) bitmap.recycle()
                    latch.countDown()
                }
            }
        } catch (error: Exception) {
            if (!bitmap.isRecycled) bitmap.recycle()
            throw error
        }
        val completed = try {
            await(latch, OCR_TIMEOUT_MS, context)
        } catch (error: Exception) {
            synchronized(lock) {
                releaseRequested = true
                if (callbackCompleted && !bitmap.isRecycled) bitmap.recycle()
            }
            throw error
        }
        synchronized(lock) {
            releaseRequested = true
            if (callbackCompleted && !bitmap.isRecycled) bitmap.recycle()
        }
        return if (completed) result.get()?.let { ScreenOcrFrame(identity, it) } else null
    }

    private fun await(
        latch: CountDownLatch,
        timeoutMillis: Long,
        context: SahabAgentExecutionContext
    ): Boolean {
        val end = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < end) {
            context.ensureActive()
            if (latch.await(POLL_INTERVAL_MS, TimeUnit.MILLISECONDS)) return true
        }
        context.ensureActive()
        return latch.count == 0L
    }

    private fun unavailable() = SahabAgentResult(
        id, SahabAgentOutcome.NEEDS_USER_INPUT,
        "تعذر الوصول إلى سياق شاشة حديث. افتح التطبيق المطلوب ثم أعد الطلب."
    )

    companion object {
        private const val CAPTURE_TIMEOUT_MS = 5_000L
        private const val OCR_TIMEOUT_MS = 15_000L
        private const val POLL_INTERVAL_MS = 100L
        private const val MAX_SNAPSHOT_CHARS = 9_000
        private const val MAX_OCR_CHARS = 7_000
        private const val MAX_RESULT_CHARS = 18_000
    }
}

/** Pure guards make stale-window rejection testable without Android framework objects. */
internal object SahabVisionAgentPolicy {
    fun targetMatches(expectedPackage: String?, actualPackage: String): Boolean =
        actualPackage.isNotBlank() &&
            (expectedPackage.isNullOrBlank() || expectedPackage == actualPackage)

    fun sameGeneration(before: Long, after: Long): Boolean =
        before >= 0L && after >= 0L && before == after
}
