package com.sahab.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Rect
import android.graphics.Path
import android.os.Build
import android.view.Display
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.security.MessageDigest

class SahabAccessibilityService : AccessibilityService() {
    private val scrollHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val packageName = event?.packageName?.toString() ?: return
        AppFocusMemory.record(packageName)
        val root = rootInActiveWindow ?: return
        if (ScreenContextMemory.currentPackage(this)?.let { it != packageName } == true) {
            ScreenResultMemory.clear()
            ScreenOcrMemory.clear()
            TextEditHistory.clear()
        }
        ScreenContextMemory.capture(this, event, root)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        scrollHandler.removeCallbacksAndMessages(null)
        TextEditHistory.clear()
        ScreenOcrMemory.clear()
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun scroll(direction: SahabCommand.Direction, steps: Int): Boolean {
        val action = if (direction == SahabCommand.Direction.DOWN) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        var started = false
        fun performNext(remaining: Int) {
            val currentRoot = rootInActiveWindow ?: return
            val scrollable = findScrollableNode(currentRoot) ?: currentRoot
            if (!scrollable.performAction(action)) return
            started = true
            if (remaining > 1) {
                scrollHandler.postDelayed({ performNext(remaining - 1) }, 450L)
            }
        }
        performNext(steps.coerceIn(1, 10))
        return started
    }

    // Compatibility overload for newer callers; the proven v5 Android action is authoritative.
    fun scroll(direction: SahabCommand.Direction, steps: Int, @Suppress("UNUSED_PARAMETER") fraction: Float): Boolean =
        scroll(direction, steps)

    fun readCurrentScreen(): String {
        val root = rootInActiveWindow ?: return "لا أستطيع قراءة الشاشة الحالية. تأكد من تفعيل خدمة إمكانية الوصول."
        val lines = linkedSetOf<String>()
        collectVisibleText(root, lines, 0)
        return if (lines.isEmpty()) "لم أجد نصوصاً أو عناصر مقروءة في الشاشة الحالية."
        else lines.take(200).joinToString("\n")
    }

    fun readCurrentScreenWithOcr(callback: (String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            callback(readCurrentScreen() + "\nميزة OCR تحتاج Android 11 أو أحدث.")
            return
        }
        val accessibilityText = readCurrentScreen()
        val capturedPackage = rootInActiveWindow?.packageName?.toString().orEmpty()
        val capturedSignature = screenFingerprint()
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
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
                        redactSensitiveRegions(bitmap)
                        ArabicOcrEngine.recognizeDetailed(this@SahabAccessibilityService, bitmap) { ocrResult ->
                            ScreenOcrMemory.record(capturedPackage, capturedSignature, ocrResult)
                            callback(ScreenTextFusion.merge(accessibilityText, ocrResult.text))
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        callback(accessibilityText + "\nتعذر التقاط الشاشة لتحليل OCR (رمز $errorCode).")
                    }
                })
        } catch (error: Exception) {
            callback(accessibilityText + "\nتعذر بدء التقاط الشاشة: ${error.message ?: "خطأ غير معروف"}")
        }
    }

    private fun redactSensitiveRegions(bitmap: Bitmap) {
        val root = rootInActiveWindow ?: return
        val metrics = resources.displayMetrics
        val scaleX = bitmap.width.toFloat() / metrics.widthPixels.coerceAtLeast(1)
        val scaleY = bitmap.height.toFloat() / metrics.heightPixels.coerceAtLeast(1)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            style = Paint.Style.FILL
        }
        val canvas = Canvas(bitmap)
        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || !node.isVisibleToUser) return
            val metadata = listOf(
                node.hintText?.toString().orEmpty(),
                node.contentDescription?.toString().orEmpty(),
                node.viewIdResourceName.orEmpty()
            ).joinToString(" ").lowercase()
            val sensitiveHint = listOf(
                "password", "passcode", "pin", "otp", "verification code",
                "security code", "cvv", "card number", "كلمة المرور", "رمز التحقق",
                "الرقم السري", "رمز الامان", "رمز الأمان"
            ).any(metadata::contains)
            if (node.isPassword || (node.isEditable && sensitiveHint)) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (bounds.width() > 0 && bounds.height() > 0) {
                    canvas.drawRect(
                        RectF(
                            bounds.left * scaleX,
                            bounds.top * scaleY,
                            bounds.right * scaleX,
                            bounds.bottom * scaleY
                        ),
                        paint
                    )
                }
            }
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                visit(child, depth + 1)
            }
        }
        visit(root, 0)
    }

    fun performNavigation(action: SahabCommand.Navigation): Boolean = when (action) {
        SahabCommand.Navigation.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
        SahabCommand.Navigation.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
        SahabCommand.Navigation.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
    }

    fun performNavigationVerified(action: SahabCommand.Navigation, callback: (Boolean, Boolean) -> Unit) {
        val before = screenFingerprint()
        val accepted = performNavigation(action)
        if (!accepted) {
            callback(false, false)
            return
        }
        scrollHandler.postDelayed({
            val after = screenFingerprint()
            callback(true, before.isNotBlank() && after.isNotBlank() && before != after)
        }, 850L)
    }

    fun longPressVerified(target: String, callback: (Boolean, Boolean) -> Unit) {
        val before = screenFingerprint()
        val accepted = longPressByLabel(target)
        if (!accepted) {
            callback(false, false)
            return
        }
        scrollHandler.postDelayed({
            val after = screenFingerprint()
            callback(true, before.isNotBlank() && after.isNotBlank() && before != after)
        }, 850L)
    }

    fun dragVerified(source: String, destination: String, callback: (Boolean, Boolean) -> Unit) {
        val before = screenFingerprint()
        val accepted = dragBetweenLabels(source, destination)
        if (!accepted) {
            callback(false, false)
            return
        }
        scrollHandler.postDelayed({
            val after = screenFingerprint()
            callback(true, before.isNotBlank() && after.isNotBlank() && before != after)
        }, 1000L)
    }

    fun clickAnyLabel(labels: List<String>): Boolean = labels.any { clickByLabel(it) }

    fun clickOrdinal(index: Int): Boolean {
        if (index !in 0..9) return false
        val root = rootInActiveWindow ?: return false
        val candidates = mutableListOf<Pair<AccessibilityNodeInfo, ScreenCandidateRanker.Candidate>>()
        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || candidates.size >= 300 || !node.isVisibleToUser || node.isPassword) return
            val label = (node.text?.toString().orEmpty() + " " + node.contentDescription?.toString().orEmpty()).trim()
            if (label.isNotBlank()) {
                var target: AccessibilityNodeInfo? = node
                var levels = 0
                while (target != null && levels < 8 && !target.isClickable) {
                    target = target.parent
                    levels++
                }
                val clickable = target
                if (clickable != null && clickable.isClickable && clickable.isEnabled && clickable.isVisibleToUser) {
                    val bounds = Rect()
                    clickable.getBoundsInScreen(bounds)
                    val minWidth = (90f * resources.displayMetrics.density).toInt()
                    val minHeight = (36f * resources.displayMetrics.density).toInt()
                    if (bounds.width() >= minWidth && bounds.height() >= minHeight &&
                        candidates.none { it.second.top == bounds.top && it.second.left == bounds.left &&
                            it.second.width == bounds.width() && it.second.height == bounds.height() }) {
                        candidates.add(clickable to ScreenCandidateRanker.Candidate(
                            label = label,
                            top = bounds.top,
                            left = bounds.left,
                            width = bounds.width(),
                            height = bounds.height(),
                            role = clickable.className?.toString().orEmpty() + " " + node.className?.toString().orEmpty(),
                            enabled = clickable.isEnabled,
                            visible = clickable.isVisibleToUser
                        ))
                    }
                }
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { collect(it, depth + 1) }
        }
        collect(root, 0)
        val minWidth = (90f * resources.displayMetrics.density).toInt()
        val minHeight = (36f * resources.displayMetrics.density).toInt()
        val ordered = ScreenCandidateRanker.orderedIndices(candidates.map { it.second }, minWidth, minHeight)
        val packageName = root.packageName?.toString().orEmpty()
        val contextualLabel = ScreenResultMemory.resolve(packageName, screenFingerprint(), index)
        val contextualIndex = contextualLabel?.let { wanted ->
            ScreenResultMemory.resolveCandidateIndex(
                ordered.map { candidates[it].second.label },
                normalizeLabel(wanted)
            )?.let { ordered.getOrNull(it) }
        }
        // Once a fresh result list supplied the ordinal meaning, never fall back
        // to a different geometric ordering if that semantic target is ambiguous.
        val selectedIndex = if (contextualLabel != null) contextualIndex ?: return false
            else ordered.getOrNull(index) ?: return false
        val selected = candidates.getOrNull(selectedIndex)?.first ?: return false
        if (selected.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val bounds = Rect()
        selected.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return false
        val path = Path().apply { moveTo(bounds.exactCenterX(), bounds.exactCenterY()) }
        return dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 80L)).build(), null, null)
    }

    fun readInteractiveResults(): List<String> {
        val root = rootInActiveWindow ?: return emptyList()
        data class ResultBucket(
            val labels: LinkedHashSet<String> = linkedSetOf(),
            var role: String = "",
            var viewId: String = "",
            val top: Int,
            val left: Int
        )
        // Group descendant text by the clickable ancestor's bounds. This extracts
        // a result card/chat row as one semantic item instead of treating its
        // title, subtitle and preview as unrelated results.
        val buckets = linkedMapOf<String, ResultBucket>()
        val metrics = resources.displayMetrics
        val minWidth = (90f * metrics.density).toInt()
        val minHeight = (36f * metrics.density).toInt()
        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || buckets.size >= 160 || !node.isVisibleToUser || node.isPassword) return
            val label = (node.text?.toString().orEmpty() + " " + node.contentDescription?.toString().orEmpty())
                .replace(Regex("\\s+"), " ").trim()
            if (label.length >= 2 && !node.isEditable) {
                var target: AccessibilityNodeInfo? = node
                var levels = 0
                while (target != null && levels < 8 && !target.isClickable) {
                    target = target.parent
                    levels++
                }
                val clickable = target
                if (clickable != null && clickable.isClickable && clickable.isEnabled && clickable.isVisibleToUser) {
                    val bounds = Rect()
                    clickable.getBoundsInScreen(bounds)
                    val plausibleContainer = bounds.width() > 0 && bounds.height() > 0 &&
                        bounds.width() >= minWidth && bounds.height() >= minHeight &&
                        bounds.width() <= (metrics.widthPixels * 0.99f).toInt() &&
                        bounds.height() <= (metrics.heightPixels * 0.82f).toInt()
                    if (plausibleContainer) {
                        val key = "${bounds.top}:${bounds.left}:${bounds.right}:${bounds.bottom}"
                        val bucket = buckets.getOrPut(key) {
                            ResultBucket(
                                role = clickable.className?.toString().orEmpty() + " " + node.className?.toString().orEmpty(),
                                viewId = clickable.viewIdResourceName.orEmpty() + " " + node.viewIdResourceName.orEmpty(),
                                top = bounds.top,
                                left = bounds.left
                            )
                        }
                        bucket.labels.add(label.take(180))
                        if (node.viewIdResourceName?.contains("result", true) == true ||
                            node.viewIdResourceName?.contains("title", true) == true) {
                            bucket.viewId += " " + node.viewIdResourceName
                        }
                    }
                }
            }
            for (index in 0 until node.childCount) node.getChild(index)?.let { collect(it, depth + 1) }
        }
        collect(root, 0)
        val candidates = buckets.values.mapNotNull { bucket ->
            val combined = AppResultAdapter.combineLabels(bucket.labels.toList())
            if (combined.isBlank()) null else AppResultAdapter.Candidate(
                combined, bucket.role, bucket.viewId, bucket.top, bucket.left
            )
        }
        val packageName = root.packageName?.toString().orEmpty()
        val results = AppResultAdapter.rank(packageName, candidates).map { it.label }.distinct().take(12)
        ScreenResultMemory.update(packageName, screenFingerprint(), results)
        return results
    }

    private fun screenFingerprint(): String {
        val root = rootInActiveWindow ?: return ""
        val parts = ArrayList<String>()
        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 24 || parts.size >= 350 || node.isPassword) return
            if (depth > 0 && !node.isVisibleToUser) return
            val text = (node.text?.toString().orEmpty() + " " +
                node.contentDescription?.toString().orEmpty()).trim()
            if (text.isNotBlank() || node.isClickable || node.isScrollable) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (bounds.width() > 0 && bounds.height() > 0) {
                    parts.add(listOf(
                        node.className?.toString().orEmpty(),
                        text.take(100),
                        bounds.left, bounds.top, bounds.right, bounds.bottom,
                        node.isClickable, node.isScrollable
                    ).joinToString("|"))
                }
            }
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
            }
        }
        collect(root, 0)
        val input = root.packageName?.toString().orEmpty() + "|" +
            root.className?.toString().orEmpty() + "|" + parts.joinToString(";")
        return MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    fun scrollVerified(
        direction: SahabCommand.Direction,
        steps: Int,
        fraction: Float,
        callback: (Boolean, Boolean) -> Unit
    ) {
        val initialRoot = rootInActiveWindow
        val targetPackage = initialRoot?.packageName?.toString().orEmpty()
        if (initialRoot == null || targetPackage.isBlank()) {
            callback(false, false)
            return
        }

        val action = if (direction == SahabCommand.Direction.DOWN) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        val total = steps.coerceIn(1, 10)
        val travelFraction = fraction.coerceIn(0.40f, 0.82f)
        var completed = 0
        var acceptedAny = false
        var changedAny = false
        var previousFingerprint = screenFingerprint()
        var finished = false
        var performNext: (() -> Unit)? = null

        fun finish() {
            if (finished) return
            finished = true
            callback(acceptedAny, changedAny)
        }

        fun verifyStep() {
            if (finished || instance !== this) return
            val currentRoot = rootInActiveWindow
            if (currentRoot?.packageName?.toString() != targetPackage) {
                finish()
                return
            }

            completed++
            val afterFingerprint = screenFingerprint()
            val changed = previousFingerprint.isNotBlank() &&
                afterFingerprint.isNotBlank() &&
                previousFingerprint != afterFingerprint
            changedAny = changedAny || changed
            previousFingerprint = afterFingerprint

            // Stop on the first unverified movement. Never stack gestures while
            // the target app is loading or while its active window has changed.
            if (!changed || completed >= total) finish()
            else performNext?.invoke()
        }

        fun dispatchSwipe(root: AccessibilityNodeInfo, target: AccessibilityNodeInfo) {
            val bounds = Rect()
            target.getBoundsInScreen(bounds)
            if (bounds.width() <= 0 || bounds.height() <= 0) {
                root.getBoundsInScreen(bounds)
            }
            if (bounds.width() <= 0 || bounds.height() <= 0) {
                finish()
                return
            }

            val width = bounds.width().toFloat()
            val height = bounds.height().toFloat()
            val minTravel = 120f * resources.displayMetrics.density
            val travel = (height * travelFraction).coerceAtLeast(minTravel)
                .coerceAtMost(height * 0.82f)
            if (travel < minTravel || width < 2f) {
                finish()
                return
            }

            val centerX = bounds.exactCenterX().coerceIn(
                bounds.left + width * 0.15f,
                bounds.right - width * 0.15f
            )
            val centerY = bounds.exactCenterY()
            val startY: Float
            val endY: Float
            if (direction == SahabCommand.Direction.DOWN) {
                startY = centerY + travel / 2f
                endY = centerY - travel / 2f
            } else {
                startY = centerY - travel / 2f
                endY = centerY + travel / 2f
            }
            if (startY < bounds.top || startY > bounds.bottom ||
                endY < bounds.top || endY > bounds.bottom
            ) {
                finish()
                return
            }

            val path = Path().apply {
                moveTo(centerX, startY)
                lineTo(centerX, endY)
            }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, 360L))
                .build()
            val gestureWatchdog = Runnable { finish() }
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        scrollHandler.removeCallbacks(gestureWatchdog)
                        acceptedAny = true
                        scrollHandler.postDelayed({ verifyStep() }, 550L)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        scrollHandler.removeCallbacks(gestureWatchdog)
                        finish()
                    }
                },
                scrollHandler
            )
            if (dispatched) {
                // dispatchGesture() only confirms queueing. Mark success after
                // onCompleted, not before the system reports completion.
                scrollHandler.postDelayed(gestureWatchdog, 2500L)
            } else {
                finish()
            }
        }

        performNext = {
            if (finished || instance !== this) {
                Unit
            } else {
                val root = rootInActiveWindow
                if (root == null || root.packageName?.toString() != targetPackage) {
                    finish()
                } else {
                    val scrollable = findScrollableNode(root) ?: root
                    val accepted = scrollable.performAction(action)
                    if (accepted) {
                        acceptedAny = true
                        scrollHandler.postDelayed({ verifyStep() }, 650L)
                    } else {
                        // Video/feed surfaces often expose no ACTION_SCROLL support.
                        // Use one bounded gesture inside the active content region.
                        dispatchSwipe(root, scrollable)
                    }
                }
            }
        }
        performNext?.invoke()
    }

    fun clickOrdinalVerified(index: Int, callback: (Boolean, Boolean) -> Unit) {
        val before = screenFingerprint()
        val packageName = rootInActiveWindow?.packageName?.toString().orEmpty()
        val targetLabel = ScreenResultMemory.resolve(packageName, before, index)
        val accepted = clickOrdinal(index)
        if (!accepted) { callback(false, false); return }
        scrollHandler.postDelayed({
            val after = screenFingerprint()
            val changed = before.isNotBlank() && after.isNotBlank() && before != after
            if (!changed && targetLabel != null) ScreenResultMemory.rememberTarget(packageName, after, targetLabel)
            callback(true, changed)
        }, 700L)
    }

    fun clickLabelVerified(target: String, callback: (Boolean, Boolean) -> Unit) {
        val before = screenFingerprint()
        val packageName = rootInActiveWindow?.packageName?.toString().orEmpty()
        val accepted = clickByLabel(target)
        if (!accepted) { callback(false, false); return }
        scrollHandler.postDelayed({
            val after = screenFingerprint()
            val changed = before.isNotBlank() && after.isNotBlank() && before != after
            if (!changed) ScreenResultMemory.rememberTarget(packageName, after, target)
            callback(true, changed)
        }, 700L)
    }

    fun clickReferenceVerified(callback: (Boolean, Boolean) -> Unit) {
        val root = rootInActiveWindow ?: run { callback(false, false); return }
        val packageName = root.packageName?.toString().orEmpty()
        val target = ScreenResultMemory.resolveReference(packageName, screenFingerprint())
        if (target.isNullOrBlank()) { callback(false, false); return }
        clickLabelVerified(target, callback)
    }

    fun submitSearch(): Boolean {
        val root = rootInActiveWindow ?: return false
        val field = findFocusedEditable(root, 0)
        if (field != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) return true
        return clickAnyLabel(listOf("بحث", "Search", "Go", "ابحث"))
    }

    fun typeIntoSearchField(value: String): Boolean {
        val cleanValue = VoiceCommandParser.removeEmoji(value)
        if (cleanValue.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        collectEditableCandidates(root, candidates, 0)
        if (candidates.isEmpty()) return false
        fun score(node: AccessibilityNodeInfo): Int {
            val label = listOf(node.hintText?.toString().orEmpty(), node.contentDescription?.toString().orEmpty(),
                node.viewIdResourceName.orEmpty(), node.text?.toString().orEmpty()).joinToString(" ").lowercase()
            return when {
                listOf("search", "بحث", "ابحث", "query").any(label::contains) -> 10
                node.isFocused -> 8
                else -> 0
            }
        }
        val ranked = candidates.map { it to score(it) }.sortedByDescending { it.second }
        val best = ranked.first()
        val selected = when {
            best.second > 0 && ranked.count { it.second == best.second } == 1 -> best.first
            candidates.size == 1 -> candidates.first()
            else -> return false
        }
        selected.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        selected.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        return selected.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, cleanValue)
        })
    }

    fun dragBetweenLabels(source: String, destination: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val start = resolveUniqueScreenTarget(root, normalizeLabel(source))?.bounds ?: return false
        val end = resolveUniqueScreenTarget(root, normalizeLabel(destination))?.bounds ?: return false
        if (start == end || start.contains(end.exactCenterX().toInt(), end.exactCenterY().toInt())) return false
        val path = Path().apply {
            moveTo(start.exactCenterX(), start.exactCenterY())
            lineTo(end.exactCenterX(), end.exactCenterY())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 700L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun longPressByLabel(target: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val selected = resolveUniqueScreenTarget(root, normalizeLabel(target)) ?: return false
        if (selected.node.isClickable &&
            selected.node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) return true
        val path = Path().apply {
            moveTo(selected.bounds.exactCenterX(), selected.bounds.exactCenterY())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 850L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun dismissKeyboard(): Boolean {
        if (!hasFocusedTextField()) return false
        return performGlobalAction(GLOBAL_ACTION_BACK)
    }

    fun copyFocusedText(): Boolean {
        val root = rootInActiveWindow ?: return false
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager

        fun readClipboard(): String? = try {
            clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(this)?.toString()
        } catch (_: Exception) { null }

        fun isReasonableCopy(value: String?, sourceText: String?): Boolean {
            if (value.isNullOrBlank() || value.length > 100_000) return false
            val source = sourceText.orEmpty()
            return source.isBlank() || source.contains(value)
        }

        fun selectedText(node: AccessibilityNodeInfo): String? {
            if (node.isPassword) return null
            val value = node.text?.toString().orEmpty()
            val start = node.textSelectionStart
            val end = node.textSelectionEnd
            return if (value.isNotBlank() && start >= 0 && end > start && end <= value.length) {
                value.substring(start, end).takeIf { it.isNotBlank() }
            } else null
        }

        fun writeAndVerify(value: String): Boolean {
            if (value.isBlank() || value.length > 100_000) return false
            return try {
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("SAHAB", value))
                readClipboard() == value
            } catch (_: Exception) { false }
        }

        fun copyNode(node: AccessibilityNodeInfo): Boolean {
            val previous = readClipboard()
            val accepted = node.performAction(AccessibilityNodeInfo.ACTION_COPY)
            if (!accepted) return false
            // No blocking wait on Android's main accessibility thread. A delayed
            // clipboard update may produce a safe false negative, never stale success.
            val copied = readClipboard()
            return copied != previous && isReasonableCopy(copied, node.text?.toString())
        }

        val field = findFocusedEditable(root, 0)
        if (field != null) {
            selectedText(field)?.let { return writeAndVerify(it) }
            if (copyNode(field)) return true
        }

        fun visit(node: AccessibilityNodeInfo, depth: Int): Boolean {
            if (depth > 30 || !node.isVisibleToUser || node.isPassword) return false
            selectedText(node)?.let { return writeAndVerify(it) }
            if (node.isFocused && copyNode(node)) return true
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                if (visit(child, depth + 1)) return true
            }
            return false
        }
        return visit(root, 0)
    }

    fun pasteIntoFocusedField(): Boolean {
        val root = rootInActiveWindow ?: return false
        val field = findFocusedEditable(root, 0) ?: return false
        val before = field.text?.toString().orEmpty()
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val pastedText = try {
            clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(this)?.toString()
        } catch (_: Exception) { null } ?: return false
        if (pastedText.isEmpty() || pastedText.length > 100_000) return false

        val start = field.textSelectionStart
        val end = field.textSelectionEnd
        val hasValidSelection = start >= 0 && end >= start && end <= before.length
        val expected = if (hasValidSelection) {
            before.substring(0, start) + pastedText + before.substring(end)
        } else null
        if (expected == before) return false

        val accepted = field.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        val refreshed = rootInActiveWindow?.let { findFocusedEditable(it, 0)?.text?.toString() }
        if (accepted && refreshed != null && refreshed != before) return true

        // ACTION_SET_TEXT fallback is safe only when the original selection is known.
        if (expected == null) return false
        val set = field.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, expected)
            }
        )
        val actual = rootInActiveWindow?.let { findFocusedEditable(it, 0)?.text?.toString() }
        return set && actual == expected
    }

    fun selectTextRangeInFocusedField(startText: String, endText: String): Boolean {
        if (startText.isBlank() || endText.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val field = findFocusedEditable(root, 0) ?: return false
        val value = field.text?.toString().orEmpty()
        val start = value.indexOf(startText, ignoreCase = true)
        if (start < 0) return false
        val endStart = value.indexOf(endText, start + startText.length, ignoreCase = true)
        if (endStart < 0) return false
        return field.performAction(
            AccessibilityNodeInfo.ACTION_SET_SELECTION,
            Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, start)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, endStart + endText.length)
            }
        )
    }

    fun selectAllInFocusedField(): Boolean {
        val root = rootInActiveWindow ?: return false
        val field = findFocusedEditable(root, 0) ?: return false
        val length = field.text?.length ?: return false
        if (length <= 0) return false
        return field.performAction(
            AccessibilityNodeInfo.ACTION_SET_SELECTION,
            Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 0)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, length)
            }
        )
    }

    /**
     * Restored compatibility with the original SAHAB APK: resolve a resource view ID
     * and click only when it identifies one unambiguous, visible and enabled target.
     */
    fun clickByViewId(viewId: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val requestedId = viewId.trim().removePrefix("@id/").removePrefix("id/")
        if (requestedId.isBlank()) return false
        val qualifiedId = if (requestedId.contains(":id/")) {
            requestedId
        } else {
            "${root.packageName}:id/$requestedId"
        }
        val matches = try {
            root.findAccessibilityNodeInfosByViewId(qualifiedId)
        } catch (_: Exception) {
            emptyList()
        }.filter { it.isVisibleToUser && it.isEnabled && !it.isPassword }
        if (matches.size != 1) return false

        var target: AccessibilityNodeInfo? = matches.first()
        var depth = 0
        while (target != null && depth < 8 &&
            !(target.isClickable && target.isEnabled && target.isVisibleToUser)
        ) {
            target = target.parent
            depth++
        }
        val clickable = target ?: matches.first()
        if (!clickable.isVisibleToUser || !clickable.isEnabled) return false
        return clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun clickByLabel(target: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val wanted = normalizeLabel(target)
        val accessibilityResult = clickUniqueMatchingNode(root, wanted)
        if (accessibilityResult != null) return accessibilityResult
        return clickOcrMappedTarget(root, target)
    }

    /**
     * OCR is only a fallback after an explicit screen-read request. A text line
     * must map to one live, visible, enabled clickable Accessibility container;
     * SAHAB never taps an arbitrary OCR coordinate.
     */
    private fun clickOcrMappedTarget(root: AccessibilityNodeInfo, target: String): Boolean {
        val packageName = root.packageName?.toString().orEmpty()
        val ocr = ScreenOcrMemory.current(packageName, screenFingerprint()) ?: return false
        if (ocr.meanConfidence < 35 || ocr.imageWidth <= 0 || ocr.imageHeight <= 0) return false

        data class ClickableBucket(
            val node: AccessibilityNodeInfo,
            val bounds: Rect,
            val labels: LinkedHashSet<String> = linkedSetOf()
        )
        val metrics = resources.displayMetrics
        val scaleX = metrics.widthPixels.toFloat() / ocr.imageWidth.toFloat()
        val scaleY = metrics.heightPixels.toFloat() / ocr.imageHeight.toFloat()
        val clickables = mutableListOf<Pair<AccessibilityNodeInfo, Rect>>()
        fun collectClickable(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || clickables.size >= 400 || !node.isVisibleToUser || node.isPassword) return
            if (node.isClickable && node.isEnabled) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (bounds.width() >= (24f * metrics.density).toInt() &&
                    bounds.height() >= (24f * metrics.density).toInt()
                ) clickables.add(node to bounds)
            }
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let { collectClickable(it, depth + 1) }
            }
        }
        collectClickable(root, 0)

        val buckets = linkedMapOf<String, ClickableBucket>()
        for (line in OcrLineGrouper.group(ocr.words)) {
            if (line.confidence < 72f || line.text.length < 2) continue
            val centerX = ((line.bounds.left + line.bounds.right) / 2f * scaleX).toInt()
            val centerY = ((line.bounds.top + line.bounds.bottom) / 2f * scaleY).toInt()
            val targetContainer = clickables
                .filter { (_, bounds) -> bounds.contains(centerX, centerY) }
                .minByOrNull { (_, bounds) -> bounds.width().toLong() * bounds.height().toLong() }
                ?: continue
            val node = targetContainer.first
            val bounds = targetContainer.second
            val identity = "${bounds.left}:${bounds.top}:${bounds.right}:${bounds.bottom}"
            val bucket = buckets.getOrPut(identity) { ClickableBucket(node, Rect(bounds)) }
            bucket.labels.add(line.text)
        }

        val candidates = buckets.values.map { bucket ->
            ScreenTargetMatcher.Candidate(
                label = bucket.labels.joinToString(" · ").take(360),
                identity = "${bucket.bounds.left}:${bucket.bounds.top}:${bucket.bounds.right}:${bucket.bounds.bottom}",
                role = bucket.node.className?.toString().orEmpty() + " ocr-clickable",
                visible = bucket.node.isVisibleToUser,
                enabled = bucket.node.isEnabled
            )
        }
        val selection = ScreenTargetMatcher.resolve(target, candidates) ?: return false
        val selected = buckets.values.elementAtOrNull(selection.index) ?: return false
        if (!selected.node.isVisibleToUser || !selected.node.isEnabled) return false
        val currentBounds = Rect()
        selected.node.getBoundsInScreen(currentBounds)
        if (currentBounds.width() <= 0 || currentBounds.height() <= 0 ||
            currentBounds != selected.bounds
        ) return false
        if (selected.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val path = Path().apply {
            moveTo(selected.bounds.exactCenterX(), selected.bounds.exactCenterY())
        }
        return dispatchGesture(
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, 80L))
                .build(),
            null,
            null
        )
    }

    fun typeIntoFocusedField(value: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val field = findFocusedEditable(root, 0) ?: return false
        return field.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
        )
    }

    fun deletePreviousWordInFocusedField(): Boolean {
        val root = rootInActiveWindow ?: return false
        val field = findFocusedEditable(root, 0) ?: return false
        val before = field.text?.toString().orEmpty()
        val cursor = field.textSelectionEnd.takeIf { it in 0..before.length } ?: before.length
        val expected = TextEditingPolicy.deletePreviousWord(before, cursor) ?: return false
        return applyVerifiedTextEdit(field, before, expected)
    }

    fun deleteSelectionInFocusedField(): Boolean {
        val root = rootInActiveWindow ?: return false
        val field = findFocusedEditable(root, 0) ?: return false
        val before = field.text?.toString().orEmpty()
        val expected = TextEditingPolicy.deleteSelection(
            before, field.textSelectionStart, field.textSelectionEnd
        ) ?: return false
        return applyVerifiedTextEdit(field, before, expected)
    }

    fun clearFocusedField(): Boolean {
        val root = rootInActiveWindow ?: return false
        val field = findFocusedEditable(root, 0) ?: return false
        val before = field.text?.toString().orEmpty()
        if (before.isEmpty()) return false
        return applyVerifiedTextEdit(field, before, "")
    }

    fun insertNewLineInFocusedField(): Boolean {
        val root = rootInActiveWindow ?: return false
        val field = findFocusedEditable(root, 0) ?: return false
        if (!field.isMultiLine) return false
        val before = field.text?.toString().orEmpty()
        val expected = TextEditingPolicy.insertAtSelection(
            before, "\n", field.textSelectionStart, field.textSelectionEnd
        )
        if (expected == before) return false
        return applyVerifiedTextEdit(field, before, expected)
    }

    fun replaceTextInFocusedField(oldText: String, newText: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val field = findFocusedEditable(root, 0) ?: return false
        val before = field.text?.toString().orEmpty()
        val cleanReplacement = VoiceCommandParser.removeEmoji(newText)
        val expected = TextEditingPolicy.replaceUnique(before, oldText, cleanReplacement) ?: return false
        return applyVerifiedTextEdit(field, before, expected)
    }

    fun undoLastTextEdit(): Boolean {
        val root = rootInActiveWindow ?: return false
        val field = findFocusedEditable(root, 0) ?: return false
        val packageName = root.packageName?.toString().orEmpty()
        val identity = textFieldIdentity(field)
        val current = field.text?.toString().orEmpty()
        val previous = TextEditHistory.undoValue(packageName, identity, current) ?: return false
        val restored = applyVerifiedTextEdit(field, current, previous, recordUndo = false)
        if (restored) TextEditHistory.consume()
        return restored
    }

    private fun applyVerifiedTextEdit(
        field: AccessibilityNodeInfo,
        before: String,
        expected: String,
        recordUndo: Boolean = true
    ): Boolean {
        if (field.isPassword || expected.length > 10_000) return false
        val root = rootInActiveWindow ?: return false
        val packageName = root.packageName?.toString().orEmpty()
        if (packageName.isBlank()) return false
        val identity = textFieldIdentity(field)
        val accepted = field.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, expected)
            }
        )
        val actual = rootInActiveWindow?.let { findFocusedEditable(it, 0)?.text?.toString() }
        val verified = accepted && actual == expected
        if (verified && recordUndo) {
            TextEditHistory.record(packageName, identity, before, expected)
        }
        return verified
    }

    private fun textFieldIdentity(field: AccessibilityNodeInfo): String {
        val bounds = Rect()
        field.getBoundsInScreen(bounds)
        return listOf(
            field.viewIdResourceName.orEmpty(),
            field.className?.toString().orEmpty(),
            field.hintText?.toString().orEmpty(),
            field.contentDescription?.toString().orEmpty(),
            bounds.left, bounds.top, bounds.right, bounds.bottom
        ).joinToString("|")
    }

    fun typeIntoMessageField(value: String): Boolean {
        if (value.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        if (root.packageName?.toString() != "com.openai.chatgpt") return false
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        collectEditableCandidates(root, candidates, 0)
        if (candidates.isEmpty()) return false

        fun score(node: AccessibilityNodeInfo): Int {
            val label = listOf(
                node.text?.toString().orEmpty(),
                node.contentDescription?.toString().orEmpty(),
                node.hintText?.toString().orEmpty(),
                node.viewIdResourceName.orEmpty()
            ).joinToString(" ").lowercase()
            return when {
                listOf("message", "ask anything", "اسأل", "اسال", "رسالة", "اكتب رسالتك",
                    "prompt", "composer", "message_input").any(label::contains) -> 10
                else -> 0
            }
        }

        val ranked = candidates.map { it to score(it) }.sortedByDescending { it.second }
        val bestScore = ranked.first().second
        val selected = if (bestScore > 0 && ranked.count { it.second == bestScore } == 1) {
            ranked.first().first
        } else {
            return false
        }
        selected.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        selected.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        return selected.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
            }
        )
    }

    private fun collectEditableCandidates(
        node: AccessibilityNodeInfo,
        output: MutableList<AccessibilityNodeInfo>,
        depth: Int
    ) {
        if (depth > 30 || output.size >= 30) return
        if (node.isEditable && !node.isPassword && node.isVisibleToUser) output.add(node)
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            collectEditableCandidates(child, output, depth + 1)
        }
    }

    fun screenContainsText(expected: String): Boolean {
        if (expected.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val wanted = normalizeLabel(expected)
        return containsVisibleText(root, wanted, 0)
    }

    private fun containsVisibleText(
        node: AccessibilityNodeInfo,
        wanted: String,
        depth: Int
    ): Boolean {
        if (depth > 30 || node.isPassword) return false
        val visible = if (node.isEditable) "" else normalizeLabel(node.text?.toString().orEmpty())
        if (visible.contains(wanted)) return true
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            if (containsVisibleText(child, wanted, depth + 1)) return true
        }
        return false
    }

    fun appendToFocusedField(value: String): Boolean {
        val cleanValue = VoiceCommandParser.removeEmoji(value)
        if (cleanValue.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val field = findFocusedEditable(root, 0) ?: return false
        val current = field.text?.toString().orEmpty()
        val combined = TextEditingPolicy.append(current, cleanValue) ?: return false
        return applyVerifiedTextEdit(field, current, combined)
    }

    fun hasFocusedTextField(): Boolean {
        val root = rootInActiveWindow ?: return false
        return findFocusedEditable(root, 0) != null
    }

    private fun readFocusedFieldText(): String? {
        val root = rootInActiveWindow ?: return null
        val field = findFocusedEditable(root, 0) ?: return null
        if (field.isPassword || !field.isVisibleToUser) return null
        return field.text?.toString()
    }

    fun typeIntoFocusedFieldVerified(value: String): Pair<Boolean, String?> {
        val cleanValue = VoiceCommandParser.removeEmoji(value)
        if (cleanValue.isEmpty()) return false to null
        val root = rootInActiveWindow ?: return false to null
        val field = findFocusedEditable(root, 0) ?: return false to null
        if (!field.isEnabled || !field.isVisibleToUser) return false to null
        val accepted = field.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, cleanValue)
            }
        )
        val actual = rootInActiveWindow?.let { findFocusedEditable(it, 0)?.text?.toString() }
        return (accepted && actual == cleanValue) to actual
    }

    fun currentModalState(): ModalState {
        val root = rootInActiveWindow ?: return ModalState.NONE
        val labels = ArrayList<String>()
        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 20 || labels.size >= 200 || node.isPassword) return
            if (depth > 0 && !node.isVisibleToUser) return
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let(labels::add)
            node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let(labels::add)
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let { collect(it, depth + 1) }
            }
        }
        collect(root, 0)
        return ModalStateClassifier.classify(
            root.packageName?.toString().orEmpty(),
            root.className?.toString().orEmpty(),
            labels
        )
    }

    fun activePackageName(): String? = rootInActiveWindow?.packageName?.toString()

    fun isPackageForeground(packageName: String): Boolean {
        return rootInActiveWindow?.packageName?.toString() == packageName
    }

    fun hasExternalWindow(): Boolean {
        val current = rootInActiveWindow?.packageName?.toString() ?: return false
        return current != "com.sahab.assistant"
    }

    /**
     * Send only from a non-empty, focused, non-password editor in another app.
     * Resolve one explicit Send control in the same active window; never use
     * fuzzy OCR matching or generic "Submit" labels for an irreversible action.
     */
    fun sendCurrentMessage(): Boolean {
        val root = rootInActiveWindow ?: return false
        val packageName = root.packageName?.toString().orEmpty()
        if (packageName.isBlank() || packageName == applicationContext.packageName) return false

        val field = findFocusedEditable(root, 0) ?: return false
        if (!field.isEnabled || !field.isVisibleToUser || field.isPassword) return false
        if (field.text?.toString().orEmpty().isBlank()) return false

        val sendLabels = setOf(
            "ارسال", "ارسل", "ارسال الرسالة",
            "send", "send message", "send a message"
        )
        val candidates = linkedMapOf<String, AccessibilityNodeInfo>()

        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || candidates.size > 20 ||
                !node.isVisibleToUser || node.isPassword
            ) return

            val labels = listOf(
                node.text?.toString().orEmpty(),
                node.contentDescription?.toString().orEmpty(),
                node.viewIdResourceName.orEmpty()
            )
            val exactLabelMatch = labels.any { normalizeLabel(it) in sendLabels }
            val resourceIdTail = node.viewIdResourceName
                ?.substringAfterLast('/')?.lowercase().orEmpty()
            if (exactLabelMatch || resourceIdTail == "send") {
                var clickable: AccessibilityNodeInfo? = node
                var parentDepth = 0
                while (clickable != null && parentDepth < 8 &&
                    !(clickable.isClickable && clickable.isEnabled &&
                        clickable.isVisibleToUser)
                ) {
                    clickable = clickable.parent
                    parentDepth++
                }

                if (clickable != null && clickable.isClickable &&
                    clickable.isEnabled && clickable.isVisibleToUser &&
                    !clickable.isPassword
                ) {
                    val bounds = Rect()
                    clickable.getBoundsInScreen(bounds)
                    val key = listOf(
                        clickable.viewIdResourceName.orEmpty(),
                        clickable.className?.toString().orEmpty(),
                        bounds.left, bounds.top, bounds.right, bounds.bottom
                    ).joinToString("|")
                    candidates.putIfAbsent(key, clickable)
                }
            }

            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
            }
        }

        collect(root, 0)
        if (candidates.size != 1) return false
        return candidates.values.single().performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun controlMedia(action: SahabCommand.MediaAction): Boolean {
        val labels = when (action) {
            SahabCommand.MediaAction.PLAY -> listOf("تشغيل الفيديو", "استئناف", "تشغيل", "Play", "Resume")
            SahabCommand.MediaAction.PAUSE -> listOf("إيقاف مؤقت", "إيقاف الفيديو", "إيقاف", "Pause")
            SahabCommand.MediaAction.MUTE -> listOf("كتم الصوت", "Mute")
            SahabCommand.MediaAction.UNMUTE -> listOf("إلغاء كتم الصوت", "تشغيل الصوت", "Unmute")
        }
        return labels.any { clickByLabel(it) }
    }

    private data class ResolvedScreenTarget(
        val node: AccessibilityNodeInfo,
        val bounds: Rect
    )

    private fun resolveUniqueScreenTarget(
        root: AccessibilityNodeInfo,
        wanted: String
    ): ResolvedScreenTarget? {
        val nodes = mutableListOf<ResolvedScreenTarget>()
        val candidates = mutableListOf<ScreenTargetMatcher.Candidate>()
        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || nodes.size >= 180 || !node.isVisibleToUser || node.isPassword) return
            val label = normalizeLabel(
                node.text?.toString().orEmpty() + " " + node.contentDescription?.toString().orEmpty()
            )
            if (label.isNotBlank()) {
                var target: AccessibilityNodeInfo? = node
                var levels = 0
                while (target != null && levels < 8 &&
                    !(target.isClickable && target.isEnabled && target.isVisibleToUser)) {
                    target = target.parent
                    levels++
                }
                val selected = target ?: node
                val bounds = Rect()
                selected.getBoundsInScreen(bounds)
                val minTouch = (24f * resources.displayMetrics.density).toInt()
                if (selected.isVisibleToUser && !selected.isPassword && selected.isEnabled &&
                    bounds.width() >= minTouch && bounds.height() >= minTouch
                ) {
                    val identity = "${bounds.left}:${bounds.top}:${bounds.right}:${bounds.bottom}"
                    nodes.add(ResolvedScreenTarget(selected, Rect(bounds)))
                    candidates.add(ScreenTargetMatcher.Candidate(
                        label = label,
                        identity = identity,
                        role = selected.className?.toString().orEmpty() + " " + node.className?.toString().orEmpty(),
                        visible = selected.isVisibleToUser,
                        enabled = selected.isEnabled
                    ))
                }
            }
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
            }
        }
        collect(root, 0)
        val selection = ScreenTargetMatcher.resolve(wanted, candidates) ?: return null
        return nodes.getOrNull(selection.index)
    }

    private fun clickUniqueMatchingNode(root: AccessibilityNodeInfo, wanted: String): Boolean? {
        val selected = resolveUniqueScreenTarget(root, wanted) ?: return null
        if (selected.node.isClickable &&
            selected.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val path = Path().apply {
            moveTo(selected.bounds.exactCenterX(), selected.bounds.exactCenterY())
        }
        return dispatchGesture(
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, 80L))
                .build(),
            null,
            null
        )
    }

    private fun findFocusedEditable(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
        if (depth > 30) return null
        if (node.isEditable && node.isFocused && !node.isPassword) return node
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val found = findFocusedEditable(child, depth + 1)
            if (found != null) return found
        }
        return null
    }

    private fun collectVisibleText(node: AccessibilityNodeInfo, output: MutableSet<String>, depth: Int) {
        if (depth > 30 || output.size >= 500 || node.isPassword) return
        if (depth > 0 && !node.isVisibleToUser) return
        val text = node.text?.toString()?.trim().orEmpty()
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        if (text.isNotBlank()) output.add(text)
        if (description.isNotBlank()) output.add(description)
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            collectVisibleText(child, output, depth + 1)
        }
    }

    private fun findScrollableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0L

        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || !node.isVisibleToUser || node.isPassword) return
            if (node.isScrollable && node.isEnabled) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                val area = bounds.width().toLong() * bounds.height().toLong()
                if (bounds.width() > 0 && bounds.height() > 0 && area > bestArea) {
                    best = node
                    bestArea = area
                }
            }
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
            }
        }

        collect(root, 0)
        return best
    }

    private fun normalizeLabel(value: String): String = value.lowercase()
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
        .replace(Regex("\\s+"), " ").trim()

    fun launchPackage(packageName: String): Boolean {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return launchExternalIntent(launchIntent)
    }

    fun launchExternalIntent(intent: android.content.Intent): Boolean {
        return try {
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(packageManager) == null) return false
            startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        @Volatile private var instance: SahabAccessibilityService? = null
        fun scrollCurrentScreen(direction: SahabCommand.Direction, steps: Int, fraction: Float = 0.65f): Boolean =
            instance?.scroll(direction, steps, fraction) ?: false
        fun scrollCurrentScreenVerified(
            direction: SahabCommand.Direction,
            steps: Int,
            fraction: Float,
            callback: (Boolean, Boolean) -> Unit
        ) {
            val service = instance
            if (service == null) callback(false, false)
            else service.scrollVerified(direction, steps, fraction, callback)
        }
        fun navigate(action: SahabCommand.Navigation): Boolean = instance?.performNavigation(action) ?: false
        fun navigateVerified(action: SahabCommand.Navigation, callback: (Boolean, Boolean) -> Unit) {
            val service = instance
            if (service == null) callback(false, false) else service.performNavigationVerified(action, callback)
        }
        fun longPressScreenElementVerified(target: String, callback: (Boolean, Boolean) -> Unit) {
            val service = instance
            if (service == null) callback(false, false) else service.longPressVerified(target, callback)
        }
        fun dragScreenElementsVerified(source: String, destination: String, callback: (Boolean, Boolean) -> Unit) {
            val service = instance
            if (service == null) callback(false, false) else service.dragVerified(source, destination, callback)
        }
        fun clickAnyScreenElement(labels: List<String>): Boolean = instance?.clickAnyLabel(labels) ?: false
        fun clickScreenOrdinal(index: Int): Boolean = instance?.clickOrdinal(index) ?: false
        fun clickScreenOrdinalVerified(index: Int, callback: (Boolean, Boolean) -> Unit) {
            val service = instance
            if (service == null) callback(false, false) else service.clickOrdinalVerified(index, callback)
        }
        fun clickScreenElementVerified(target: String, callback: (Boolean, Boolean) -> Unit) {
            val service = instance
            if (service == null) callback(false, false) else service.clickLabelVerified(target, callback)
        }
        fun clickLastVerifiedTarget(callback: (Boolean, Boolean) -> Unit) {
            val service = instance
            if (service == null) callback(false, false) else service.clickReferenceVerified(callback)
        }
        fun typeSearchText(value: String): Boolean = instance?.typeIntoSearchField(value) ?: false
        fun submitSearch(): Boolean = instance?.submitSearch() ?: false
        fun readScreen(): String = instance?.readCurrentScreen() ?: "خدمة إمكانية الوصول غير مفعلة."
        fun readInteractiveResults(): List<String> = instance?.readInteractiveResults() ?: emptyList()
        fun readScreenWithOcr(callback: (String) -> Unit) {
            val service = instance
            if (service == null) callback("خدمة إمكانية الوصول غير مفعلة.")
            else service.readCurrentScreenWithOcr(callback)
        }
        fun clickScreenElement(target: String): Boolean = instance?.clickByLabel(target) ?: false
        fun clickViewById(viewId: String): Boolean = instance?.clickByViewId(viewId) ?: false
        fun longPressScreenElement(target: String): Boolean = instance?.longPressByLabel(target) ?: false
        fun dragScreenElements(source: String, destination: String): Boolean =
            instance?.dragBetweenLabels(source, destination) ?: false
        fun dismissKeyboard(): Boolean = instance?.dismissKeyboard() ?: false
        fun copyFocusedText(): Boolean = instance?.copyFocusedText() ?: false
        fun pasteIntoFocusedField(): Boolean = instance?.pasteIntoFocusedField() ?: false
        fun selectAllInFocusedField(): Boolean = instance?.selectAllInFocusedField() ?: false
        fun selectTextRange(startText: String, endText: String): Boolean =
            instance?.selectTextRangeInFocusedField(startText, endText) ?: false
        fun deletePreviousWord(): Boolean = instance?.deletePreviousWordInFocusedField() ?: false
        fun deleteSelection(): Boolean = instance?.deleteSelectionInFocusedField() ?: false
        fun deleteAllText(): Boolean = instance?.clearFocusedField() ?: false
        fun insertNewLine(): Boolean = instance?.insertNewLineInFocusedField() ?: false
        fun replaceText(oldText: String, newText: String): Boolean =
            instance?.replaceTextInFocusedField(oldText, newText) ?: false
        fun undoTextEdit(): Boolean = instance?.undoLastTextEdit() ?: false
        fun typeText(value: String): Boolean = instance?.typeIntoFocusedField(value) ?: false
        fun typeIntoMessageField(value: String): Boolean = instance?.typeIntoMessageField(value) ?: false
        fun screenContainsText(expected: String): Boolean = instance?.screenContainsText(expected) ?: false
        fun appendText(value: String): Boolean = instance?.appendToFocusedField(value) ?: false
        fun readFocusedFieldText(): String? = instance?.readFocusedFieldText()
        fun typeFocusedFieldVerified(value: String): Pair<Boolean, String?> =
            instance?.typeIntoFocusedFieldVerified(value) ?: (false to null)
        fun hasFocusedTextField(): Boolean = instance?.hasFocusedTextField() ?: false
        fun currentModalState(): ModalState = instance?.currentModalState() ?: ModalState.NONE
        fun previousAppPackage(): String? = AppFocusMemory.previousPackage(currentPackage())
        fun isPackageForeground(packageName: String): Boolean = instance?.isPackageForeground(packageName) ?: false
        fun hasExternalWindow(): Boolean = instance?.hasExternalWindow() ?: false
        fun sendMessage(): Boolean = instance?.sendCurrentMessage() ?: false
        fun controlMedia(action: SahabCommand.MediaAction): Boolean = instance?.controlMedia(action) ?: false
        fun launchApp(packageName: String): Boolean = instance?.launchPackage(packageName) ?: false
        fun launchIntent(intent: android.content.Intent): Boolean = instance?.launchExternalIntent(intent) ?: false
        fun currentPackage(): String? = instance?.activePackageName()
        fun currentScreenSignature(): String? = instance?.let { ScreenContextMemory.currentSignature(it) }
        fun isEnabled(): Boolean = instance != null
    }
}
