package com.sahab.assistant

import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import androidx.core.content.ContextCompat
import java.io.Closeable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * Captures a privacy-redacted screen, runs local semantic grounding off the main
 * thread, then re-reads the live accessibility tree before exposing a match.
 */
internal class ScreenVisualGroundingCoordinator(
    private val service: SahabAccessibilityService
) : Closeable {
    private val mainExecutor = ContextCompat.getMainExecutor(service)
    private val closed = AtomicBoolean(false)
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "Sahab-Visual-Grounding").apply { isDaemon = true }
    }

    @Volatile
    private var model: GoClickScreenGrounder? = null

    fun locate(
        targetDescription: String,
        callback: (ScreenVisualGroundingOutcome) -> Unit
    ) {
        if (closed.get()) {
            callback(ScreenVisualGroundingOutcome.failure("محرك الرؤية متوقف"))
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            callback(ScreenVisualGroundingOutcome.failure("الرؤية البصرية تحتاج Android 11 أو أحدث"))
            return
        }
        val query = targetDescription.trim()
        if (query.length !in 2..200) {
            callback(ScreenVisualGroundingOutcome.failure("صف العنصر المطلوب بعبارة من حرفين إلى 200 حرف"))
            return
        }

        val initialRoot = service.rootInActiveWindow
        if (initialRoot == null) {
            callback(ScreenVisualGroundingOutcome.failure("لا توجد نافذة تطبيق نشطة لتحليلها"))
            return
        }
        val initialPackage = initialRoot.packageName?.toString().orEmpty()
        val initialSignature = currentScreenFingerprint()

        try {
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : android.accessibilityservice.AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(
                        screenshot: android.accessibilityservice.AccessibilityService.ScreenshotResult
                    ) {
                        val hardwareBuffer = screenshot.hardwareBuffer
                        if (closed.get()) {
                            hardwareBuffer.close()
                            return
                        }
                        val bitmap = try {
                            Bitmap.wrapHardwareBuffer(hardwareBuffer, screenshot.colorSpace)
                                ?.copy(Bitmap.Config.ARGB_8888, true)
                        } finally {
                            hardwareBuffer.close()
                        }

                        if (bitmap == null) {
                            if (!closed.get()) {
                                callback(ScreenVisualGroundingOutcome.failure("تعذر تجهيز صورة الشاشة"))
                            }
                            return
                        }

                        val captureRoot = service.rootInActiveWindow
                        if (ScreenFingerprint.create(captureRoot) != initialSignature) {
                            bitmap.recycle()
                            if (!closed.get()) {
                                callback(
                                    ScreenVisualGroundingOutcome.failure(
                                        "تغيرت الشاشة أثناء التقاطها؛ أعد المحاولة"
                                    )
                                )
                            }
                            return
                        }

                        try {
                            redactSensitiveWindows(bitmap)
                        } catch (_: Exception) {
                            bitmap.recycle()
                            if (!closed.get()) {
                                callback(
                                    ScreenVisualGroundingOutcome.failure(
                                        "تعذر إخفاء البيانات الحساسة؛ أوقفت التحليل البصري"
                                    )
                                )
                            }
                            return
                        }

                        try {
                            worker.execute {
                                runInference(
                                    bitmap = bitmap,
                                    query = query,
                                    packageName = initialPackage,
                                    signature = initialSignature,
                                    callback = callback
                                )
                            }
                        } catch (error: Exception) {
                            bitmap.recycle()
                            if (!closed.get()) {
                                callback(
                                    ScreenVisualGroundingOutcome.failure(
                                        error.message ?: "تعذر تشغيل محرك الرؤية"
                                    )
                                )
                            }
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        if (!closed.get()) {
                            callback(
                                ScreenVisualGroundingOutcome.failure(
                                    "تعذر التقاط الشاشة للتحليل البصري (رمز $errorCode)"
                                )
                            )
                        }
                    }
                }
            )
        } catch (error: Exception) {
            if (!closed.get()) {
                callback(
                    ScreenVisualGroundingOutcome.failure(
                        error.message ?: "تعذر بدء التقاط الشاشة"
                    )
                )
            }
        }
    }

    private fun runInference(
        bitmap: Bitmap,
        query: String,
        packageName: String,
        signature: String,
        callback: (ScreenVisualGroundingOutcome) -> Unit
    ) {
        val point = try {
            if (closed.get()) return
            val activeModel = model ?: GoClickScreenGrounder().also {
                it.initialize(service.applicationContext)
                model = it
            }
            activeModel.locate(bitmap, query)
        } catch (error: Exception) {
            if (!closed.get()) mainExecutor.execute {
                callback(
                    ScreenVisualGroundingOutcome.failure(
                        error.message ?: "فشل تحليل صورة الشاشة"
                    )
                )
            }
            null
        } finally {
            bitmap.recycle()
        } ?: return

        if (closed.get()) return
        mainExecutor.execute {
            if (closed.get()) return@execute
            val currentRoot = service.rootInActiveWindow
            val currentPackage = currentRoot?.packageName?.toString().orEmpty()
            val currentSignature = currentScreenFingerprint()

            if (currentPackage != packageName || currentSignature != signature) {
                callback(
                    ScreenVisualGroundingOutcome(
                        success = false,
                        point = null,
                        matchedElementLabel = null,
                        matchedElementBounds = null,
                        actionableAccessibilityMatch = false,
                        staleScreen = true,
                        error = "تغيرت الشاشة أثناء التحليل؛ أعد تحديد العنصر على الشاشة الحالية"
                    )
                )
                return@execute
            }

            val freshSnapshot = AccessibilityScreenSnapshotReader.capture(service)
            val displayX = (point.normalizedX * freshSnapshot.screenWidth).roundToInt()
            val displayY = (point.normalizedY * freshSnapshot.screenHeight).roundToInt()

            val foregroundWindowId = freshSnapshot.windows.firstOrNull { it.active }?.id
                ?: freshSnapshot.windows.firstOrNull { it.focused }?.id
                ?: freshSnapshot.windows.maxByOrNull { it.layer }?.id
            val matched = freshSnapshot.elements.asSequence()
                .filter { element ->
                    (foregroundWindowId == null || element.windowId == foregroundWindowId) &&
                    element.visible && element.enabled && !element.password &&
                        element.bounds.isValid &&
                        displayX >= element.bounds.left && displayX < element.bounds.right &&
                        displayY >= element.bounds.top && displayY < element.bounds.bottom &&
                        element.clickable
                }
                .minByOrNull { it.bounds.area }

            callback(
                ScreenVisualGroundingOutcome(
                    success = true,
                    point = point,
                    matchedElementLabel = matched?.let {
                        listOf(it.label, it.hint, it.role).firstOrNull(String::isNotBlank).orEmpty()
                    },
                    matchedElementBounds = matched?.bounds,
                    actionableAccessibilityMatch = matched != null,
                    staleScreen = false,
                    error = null
                )
            )
        }
    }


    private fun currentScreenFingerprint(): String {
        val windows = runCatching { service.windows }.getOrNull().orEmpty()
        if (windows.isEmpty()) return ScreenFingerprint.create(service.rootInActiveWindow)
        return windows.sortedBy { it.layer }.joinToString("#") { window ->
            val root = runCatching { window.root }.getOrNull()
            "${window.id}:${window.type}:${window.layer}:${window.isActive}:${window.isFocused}:" +
                ScreenFingerprint.create(root)
        }
    }

    private fun redactSensitiveWindows(bitmap: Bitmap) {
        val roots = ArrayList<android.view.accessibility.AccessibilityNodeInfo>()
        service.rootInActiveWindow?.let(roots::add)
        runCatching { service.windows }.getOrNull().orEmpty().forEach { window ->
            runCatching { window.root }.getOrNull()?.let(roots::add)
        }
        val uniqueRoots = roots.distinctBy(ScreenFingerprint::create)
        check(uniqueRoots.isNotEmpty()) { "لا توجد شجرة وصول لحماية بيانات الشاشة" }
        uniqueRoots.forEach { root ->
            AccessibilitySensitiveRegionRedactor.redact(
                bitmap,
                root,
                service.resources.displayMetrics
            )
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        worker.shutdownNow()
        Thread({
            try {
                worker.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS)
                model?.close()
                model = null
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }, "Sahab-Visual-Cleanup").apply { isDaemon = true }.start()
    }
}

internal data class ScreenVisualGroundingOutcome(
    val success: Boolean,
    val point: ScreenGroundingPoint?,
    val matchedElementLabel: String?,
    val matchedElementBounds: ScreenElementBounds?,
    val actionableAccessibilityMatch: Boolean,
    val staleScreen: Boolean,
    val error: String?
) {
    val safeToTap: Boolean
        get() = success && !staleScreen && point?.isValid == true &&
            actionableAccessibilityMatch && matchedElementBounds?.isValid == true

    companion object {
        fun failure(message: String) = ScreenVisualGroundingOutcome(
            success = false,
            point = null,
            matchedElementLabel = null,
            matchedElementBounds = null,
            actionableAccessibilityMatch = false,
            staleScreen = false,
            error = message
        )
    }
}
