package com.sahab.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Rect
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.Toast
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

internal object AccessibilityWindowRootPolicy {
    fun isApplicationWindow(windowType: Int?): Boolean =
        windowType == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION
}

internal class SahabAccessibilityService : AccessibilityService() {
    private val scrollHandler = Handler(Looper.getMainLooper())
    private val pendingTargetWaitCancellations = java.util.concurrent.ConcurrentHashMap.newKeySet<() -> Unit>()
    private val interactionGenerationTracker = InteractionGenerationTracker()
    private var diagnosticCaptureButton: Button? = null
    private val scrollController by lazy(LazyThreadSafetyMode.NONE) {
        AccessibilityScrollController(this, scrollHandler) { instance === this }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        interactionGenerationTracker.invalidate()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val accessibilityEvent = event ?: return
        val invalidatingEvent = AccessibilityGenerationEventPolicy.invalidatesTarget(
            accessibilityEvent.eventType
        )

        // Invalidate target snapshots even when Android temporarily exposes no
        // application root (for example during window replacement or teardown).
        // Returning before observing the event would leave a previously focused
        // editor lease looking current after its window had disappeared.
        val root = currentApplicationRoot()
        val packageName = root?.packageName?.toString()
            ?.takeIf { it.isNotBlank() }
            ?: accessibilityEvent.packageName?.toString()?.takeIf { it.isNotBlank() }

        interactionGenerationTracker.observeEvent(packageName, invalidatingEvent)
        if (packageName.isNullOrBlank()) {
            if (root == null) removeDiagnosticCaptureOverlay()
            return
        }

        // Screen capture and app-focus learning require a live application root;
        // generation invalidation above deliberately does not.
        val applicationRoot = root ?: run {
            removeDiagnosticCaptureOverlay()
            return
        }
        val pendingDiagnosticPackage =
            AccessibilityDiagnosticCaptureCoordinator.pendingPackage(this)
        if (pendingDiagnosticPackage == applicationRoot.packageName?.toString()) {
            showDiagnosticCaptureOverlay()
        } else {
            removeDiagnosticCaptureOverlay()
        }
        AppFocusMemory.record(packageName)
        if (ScreenContextMemory.currentPackage(this)?.let { it != packageName } == true) {
            ScreenResultMemory.clear()
            ScreenOcrMemory.clear()
            TextEditHistory.clear()
        }
        ScreenContextMemory.capture(this, event, applicationRoot)
    }

    override fun onInterrupt() = Unit

    /**
     * A temporary, touchable accessibility overlay lets the user navigate
     * to the exact screen first, then explicitly capture that screen.
     */
    private fun showDiagnosticCaptureOverlay() {
        if (diagnosticCaptureButton != null) return
        val button = Button(this).apply {
            text = "التقاط بنية الشاشة"
            isAllCaps = false
            contentDescription = "التقاط بنية شاشة التطبيق الحالية في سحاب"
            setOnClickListener {
                val liveRoot = currentApplicationRoot()
                val captured = liveRoot != null &&
                    AccessibilityDiagnosticCaptureCoordinator.captureNow(this@SahabAccessibilityService, liveRoot)
                if (captured) {
                    removeDiagnosticCaptureOverlay()
                    Toast.makeText(
                        this@SahabAccessibilityService,
                        "تم التقاط بنية الشاشة محلياً",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    text = "تعذر الالتقاط — حاول مجدداً"
                }
            }
        }
        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (18 * resources.displayMetrics.density).toInt()
        }
        try {
            getSystemService(WindowManager::class.java).addView(button, layoutParams)
            diagnosticCaptureButton = button
        } catch (_: Exception) {
            diagnosticCaptureButton = null
        }
    }

    private fun removeDiagnosticCaptureOverlay() {
        val button = diagnosticCaptureButton ?: return
        diagnosticCaptureButton = null
        runCatching { getSystemService(WindowManager::class.java).removeView(button) }
    }

    /** Captures one fresh immutable semantic snapshot for the read-only vision agent. */
    internal fun captureSemanticSnapshotForVision(): ScreenSemanticSnapshot? {
        val snapshot = runCatching { AccessibilityScreenSnapshotReader.capture(this) }.getOrNull()
            ?: return null
        return snapshot.takeIf { it.packageName.isNotBlank() && it.elements.isNotEmpty() }
    }

    /**
     * Android 11+ screenshot bridge. The hardware buffer is copied to an app-owned
     * software bitmap and closed immediately; no screenshot is written to disk.
     */
    internal fun captureBitmapForVision(callback: (Bitmap?) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            callback(null)
            return
        }
        val screenshotCallback = object : AccessibilityService.TakeScreenshotCallback {
            override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                val buffer = screenshot.hardwareBuffer
                val bitmap = try {
                    val wrapped = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                    try {
                        wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                    } finally {
                        wrapped?.recycle()
                    }
                } catch (_: Exception) {
                    null
                } finally {
                    buffer.close()
                }
                callback(bitmap)
            }

            override fun onFailure(errorCode: Int) {
                callback(null)
            }
        }
        runCatching {
            takeScreenshot(android.view.Display.DEFAULT_DISPLAY, mainExecutor, screenshotCallback)
        }.onFailure { callback(null) }
    }

    /** Current generation for short-lived target/session validation. */
    fun currentInteractionGeneration(): Long =
        interactionGenerationTracker.current()

    /**
     * Returns the highest-priority application window, excluding the system
     * keyboard and accessibility overlays even when one of them is active.
     */
    internal fun currentApplicationRoot(): AccessibilityNodeInfo? {
        val windowResult = runCatching { windows }
        if (windowResult.isSuccess) {
            // An empty successful enumeration is meaningful: do not substitute
            // the active root, which may belong to the system input method.
            return windowResult.getOrNull().orEmpty()
                .asSequence()
                .filter {
                    it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION
                }
                .sortedWith(
                    compareByDescending<android.view.accessibility.AccessibilityWindowInfo> { it.isActive }
                        .thenByDescending { it.isFocused }
                        .thenByDescending { it.layer }
                )
                .mapNotNull { window -> runCatching { window.root }.getOrNull() }
                .firstOrNull()
        }

        // OEM fallback is restricted to a root whose own window is confirmed
        // as an application window. Unknown/system/IME roots fail closed.
        val fallbackRoot = rootInActiveWindow ?: return null
        return fallbackRoot.takeIf {
            AccessibilityWindowRootPolicy.isApplicationWindow(
                runCatching { it.window?.type }.getOrNull()
            )
        }
    }

    /**
     * Returns a content-minimized diagnostic snapshot of the current application
     * window. Invoke only from an explicit user-requested export action.
     * Nothing is written to disk or transmitted by this method.
     */
    internal fun captureCurrentApplicationTreeDiagnostics(): String? {
        val applicationRoot = currentApplicationRoot() ?: return null
        val packageName = applicationRoot.packageName?.toString()
            ?.takeIf { it.isNotBlank() } ?: return null
        return AccessibilityTreeDiagnostics.capture(applicationRoot, packageName)?.toJson()
    }

    /**
     * Resolves one focused, safe editor from an Android application window.
     * The input-method window is deliberately excluded: rootInActiveWindow may
     * point at a system/IME surface while the app editor remains focused.
     */
    internal fun focusedEditableApplicationTarget(): Pair<AccessibilityNodeInfo, AccessibilityNodeInfo>? {
        val windowResult = runCatching { windows }
        if (windowResult.isSuccess) {
            val candidates = windowResult.getOrNull().orEmpty()
                .filter {
                    it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION
                }
                .sortedWith(
                    compareByDescending<android.view.accessibility.AccessibilityWindowInfo> { it.isActive }
                        .thenByDescending { it.isFocused }
                        .thenByDescending { it.layer }
                )
                .mapNotNull { window ->
                    val root = runCatching { window.root }.getOrNull() ?: return@mapNotNull null
                    val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root)
                        ?: return@mapNotNull null
                    if (field.packageName?.toString() != root.packageName?.toString()) {
                        return@mapNotNull null
                    }
                    root to field
                }
            return candidates.singleOrNull()
        }

        // Enumeration failure is the only OEM fallback case, and the active
        // root must independently prove that it belongs to an app window.
        val root = rootInActiveWindow ?: return null
        if (!AccessibilityWindowRootPolicy.isApplicationWindow(
                runCatching { root.window?.type }.getOrNull()
            )
        ) return null
        val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root) ?: return null
        return root to field
    }

    internal fun focusedInteractionTargetSnapshotForPackage(
        expectedPackage: String
    ): InteractionTargetSnapshot? {
        if (expectedPackage.isBlank()) return null
        val candidateRoots = mutableListOf<AccessibilityNodeInfo>()
        val windowResult = runCatching { windows }
        if (windowResult.isSuccess) {
            windowResult.getOrNull().orEmpty()
                .filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }
                .sortedByDescending { it.isActive }
                .mapNotNullTo(candidateRoots) { runCatching { it.root }.getOrNull() }
        } else {
            // Only use the OEM fallback when enumeration failed, and only if
            // the active root's own window type confirms an application window.
            rootInActiveWindow?.let { activeRoot ->
                if (AccessibilityWindowRootPolicy.isApplicationWindow(
                        runCatching { activeRoot.window?.type }.getOrNull()
                    )
                ) {
                    candidateRoots.add(activeRoot)
                }
            }
        }

        val matches = candidateRoots.mapNotNull { root ->
            if (root.packageName?.toString() != expectedPackage) return@mapNotNull null
            val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root)
                ?: return@mapNotNull null
            if (field.packageName?.toString() != expectedPackage) return@mapNotNull null
            val bounds = Rect()
            field.getBoundsInScreen(bounds)
            InteractionTargetSnapshot(
                packageName = expectedPackage,
                windowId = field.windowId,
                viewIdResourceName = field.viewIdResourceName,
                className = field.className?.toString().orEmpty(),
                bounds = bounds.takeIf { it.width() > 0 && it.height() > 0 }?.let {
                    InteractionBounds(it.left, it.top, it.right, it.bottom)
                },
                generation = currentInteractionGeneration()
            ).takeIf { it.isIdentifiable }
        }
        // Multiple independently focused editors across app windows are
        // ambiguous; never choose the first one merely because it is active.
        return matches.singleOrNull()
    }

    /**
     * Captures the single safe focused editor as an immutable, content-free
     * identity snapshot. No field text is read or retained here.
     */
    internal fun focusedInteractionTargetSnapshot(): InteractionTargetSnapshot? {
        val (root, field) = focusedEditableApplicationTarget() ?: return null
        val bounds = Rect()
        field.getBoundsInScreen(bounds)
        val snapshot = InteractionTargetSnapshot(
            packageName = field.packageName?.toString()
                ?.takeIf { it.isNotBlank() }
                ?: root.packageName?.toString().orEmpty(),
            windowId = field.windowId,
            viewIdResourceName = field.viewIdResourceName,
            className = field.className?.toString().orEmpty(),
            bounds = bounds.takeIf { it.width() > 0 && it.height() > 0 }?.let {
                InteractionBounds(it.left, it.top, it.right, it.bottom)
            },
            generation = currentInteractionGeneration()
        )
        return snapshot.takeIf { it.isIdentifiable }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        pendingTargetWaitCancellations.toList().forEach { cancel -> runCatching { cancel() } }
        removeDiagnosticCaptureOverlay()
        scrollController.cancelActiveOperation()
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        pendingTargetWaitCancellations.toList().forEach { cancel -> runCatching { cancel() } }
        removeDiagnosticCaptureOverlay()
        // Complete any in-flight verified-scroll callback before removing its
        // watchdog/verification messages from the main-thread handler.
        scrollController.cancelActiveOperation()
        scrollHandler.removeCallbacksAndMessages(null)
        interactionGenerationTracker.invalidate()
        TextEditHistory.clear()
        ScreenOcrMemory.clear()
        if (instance === this) instance = null
        super.onDestroy()
    }

    @Deprecated("Use scrollVerifiedResult; this synchronous API cannot verify completion.")
    fun scroll(direction: SahabCommand.Direction, steps: Int): Boolean =
        scrollController.scroll(direction, steps)

    // Compatibility overload retained for existing callers.
    @Deprecated("Use scrollVerifiedResult; this synchronous API cannot verify completion.")
    fun scroll(
        direction: SahabCommand.Direction,
        steps: Int,
        @Suppress("UNUSED_PARAMETER") fraction: Float
    ): Boolean = scrollController.scroll(direction, steps)

    private val screenReader by lazy(LazyThreadSafetyMode.NONE) {
        AccessibilityScreenReader(this)
    }

    fun readCurrentScreen(): String = screenReader.readCurrentScreen()

    fun readCurrentScreenWithOcr(callback: (String) -> Unit) {
        screenReader.readWithOcr(callback, recordFieldObservations = true)
    }

    fun performNavigation(action: SahabCommand.Navigation): Boolean = when (action) {
        SahabCommand.Navigation.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
        SahabCommand.Navigation.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
        SahabCommand.Navigation.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
    }

    private fun actionVerifier() = AccessibilityActionVerifier(
        handler = scrollHandler,
        screenFingerprint = ::screenFingerprint,
        currentPackage = { currentApplicationRoot()?.packageName?.toString() },
        currentGeneration = { currentInteractionGeneration() },
        isCurrentService = { instance === this }
    )

    fun performNavigationVerifiedResult(
        action: SahabCommand.Navigation,
        callback: (ActionVerificationResult) -> Unit
    ) {
        val before = navigationDestinationSnapshot()
        val expectedHomePackage = if (action == SahabCommand.Navigation.HOME) {
            runCatching {
                val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                packageManager.resolveActivity(homeIntent, 0)?.activityInfo?.packageName
            }.getOrNull()
        } else {
            null
        }
        val expectedRecentsPackage = if (action == SahabCommand.Navigation.RECENTS) {
            configuredRecentsPackage()
        } else {
            null
        }
        val accepted = performNavigation(action)
        if (!accepted) {
            callback(
                VoiceTaskActionVerifier.classify(
                    actionAccepted = false,
                    postconditionVerified = null,
                    evidenceFresh = false,
                    evidenceSource = ActionEvidenceSource.NONE,
                    reasonCode = "GLOBAL_NAVIGATION_DISPATCH_REJECTED",
                    action = UniversalInteractionAction.NAVIGATE
                )
            )
            return
        }

        val deadline = SystemClock.uptimeMillis() + 2_500L
        val completed = java.util.concurrent.atomic.AtomicBoolean(false)
        var previousStableKey: String? = null
        var stableSamples = 0

        fun finish(result: ActionVerificationResult) {
            if (completed.compareAndSet(false, true)) callback(result)
        }

        val poll = object : Runnable {
            override fun run() {
                if (completed.get()) return
                if (instance !== this@SahabAccessibilityService) {
                    finish(
                        VoiceTaskActionVerifier.classify(
                            actionAccepted = true,
                            postconditionVerified = null,
                            evidenceFresh = false,
                            evidenceSource = ActionEvidenceSource.NONE,
                            reasonCode = "NAVIGATION_SERVICE_REPLACED",
                            action = UniversalInteractionAction.NAVIGATE
                        )
                    )
                    return
                }

                val after = navigationDestinationSnapshot()
                val reached = NavigationDestinationPostconditionPolicy.isReached(
                    action = action,
                    before = before,
                    after = after,
                    expectedHomePackage = expectedHomePackage,
                    expectedRecentsPackage = expectedRecentsPackage
                )
                if (reached && after != null) {
                    val stableKey = listOf(
                        after.packageName,
                        after.windowId,
                        after.windowType,
                        after.screenSignature
                    ).joinToString("|")
                    if (stableKey == previousStableKey) {
                        stableSamples++
                    } else {
                        previousStableKey = stableKey
                        stableSamples = 1
                    }
                    if (stableSamples >= 2) {
                        finish(
                            VoiceTaskActionVerifier.classify(
                                actionAccepted = true,
                                postconditionVerified = true,
                                evidenceFresh = true,
                                evidenceSource = ActionEvidenceSource.NAVIGATION_DESTINATION,
                                reasonCode = when (action) {
                                    SahabCommand.Navigation.HOME -> "NAVIGATION_HOME_DESTINATION_CONFIRMED"
                                    SahabCommand.Navigation.BACK -> "NAVIGATION_BACK_DESTINATION_CONFIRMED"
                                    SahabCommand.Navigation.RECENTS -> "NAVIGATION_RECENTS_DESTINATION_CONFIRMED"
                                },
                                action = UniversalInteractionAction.NAVIGATE
                            )
                        )
                        return
                    }
                } else {
                    previousStableKey = null
                    stableSamples = 0
                }

                if (SystemClock.uptimeMillis() >= deadline) {
                    finish(
                        VoiceTaskActionVerifier.classify(
                            actionAccepted = true,
                            postconditionVerified = null,
                            evidenceFresh = after != null,
                            evidenceSource = if (after != null) {
                                ActionEvidenceSource.NAVIGATION_DESTINATION
                            } else {
                                ActionEvidenceSource.NONE
                            },
                            reasonCode = when (action) {
                                SahabCommand.Navigation.HOME ->
                                    if (expectedHomePackage.isNullOrBlank()) "NAVIGATION_HOME_LAUNCHER_UNRESOLVED"
                                    else "NAVIGATION_HOME_DESTINATION_NOT_CONFIRMED"
                                SahabCommand.Navigation.BACK -> "NAVIGATION_BACK_DESTINATION_NOT_CONFIRMED"
                                SahabCommand.Navigation.RECENTS -> "NAVIGATION_RECENTS_DESTINATION_NOT_CONFIRMED"
                            },
                            action = UniversalInteractionAction.NAVIGATE
                        )
                    )
                    return
                }

                if (!scrollHandler.postDelayed(this, 150L)) {
                    finish(
                        VoiceTaskActionVerifier.classify(
                            actionAccepted = true,
                            postconditionVerified = null,
                            evidenceFresh = false,
                            evidenceSource = ActionEvidenceSource.NONE,
                            reasonCode = "NAVIGATION_POSTCONDITION_SCHEDULING_FAILED",
                            action = UniversalInteractionAction.NAVIGATE
                        )
                    )
                }
            }
        }

        if (!scrollHandler.postDelayed(poll, 180L)) {
            finish(
                VoiceTaskActionVerifier.classify(
                    actionAccepted = true,
                    postconditionVerified = null,
                    evidenceFresh = false,
                    evidenceSource = ActionEvidenceSource.NONE,
                    reasonCode = "NAVIGATION_POSTCONDITION_SCHEDULING_FAILED",
                    action = UniversalInteractionAction.NAVIGATE
                )
            )
        }
    }

    /**
     * Reads the framework's configured Recents component so OEM launchers are
     * not guessed from a hard-coded package name. This is best-effort metadata:
     * if the resource is absent or malformed, RECENTS verification fails closed.
     */
    private fun configuredRecentsPackage(): String? = runCatching {
        val resourceId = resources.getIdentifier(
            "config_recentsComponentName",
            "string",
            "android"
        )
        if (resourceId == 0) return@runCatching null
        val configuredComponent = android.content.ComponentName.unflattenFromString(
            resources.getString(resourceId)
        )
        configuredComponent?.packageName?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun navigationDestinationSnapshot(): NavigationDestinationSnapshot? {
        val activeWindow = runCatching { windows }
            .getOrNull()
            .orEmpty()
            .asSequence()
            .filter { it.isActive || it.isFocused }
            .sortedWith(
                compareByDescending<android.view.accessibility.AccessibilityWindowInfo> { it.isFocused }
                    .thenByDescending { it.isActive }
                    .thenByDescending { it.layer }
            )
            .firstOrNull()
        val root = activeWindow?.let { runCatching { it.root }.getOrNull() }
            ?: currentApplicationRoot()
            ?: return null
        val packageName = root.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val signature = ScreenFingerprint.create(root).takeIf { it.isNotBlank() } ?: return null
        val window = activeWindow ?: runCatching { root.window }.getOrNull()
        val windowId = window?.id ?: root.windowId
        val windowType = window?.type
            ?: runCatching { root.window?.type }.getOrNull()
            ?: return null
        return NavigationDestinationSnapshot(
            packageName = packageName,
            windowId = windowId,
            windowType = windowType,
            isActive = window?.isActive ?: true,
            isFocused = window?.isFocused ?: true,
            screenSignature = signature
        )
    }

    fun performNavigationVerified(action: SahabCommand.Navigation, callback: (Boolean, Boolean) -> Unit) {
        performNavigationVerifiedResult(action) { callback(it.actionAccepted, it.isVerifiedSuccess) }
    }

    private fun captureLongPressTargetState(
        target: String
    ): AccessibilityLongPressTargetState? {
        val root = currentApplicationRoot() ?: return null
        val packageName = root.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val resolved = AccessibilityTargetResolver.resolveUnique(
            root,
            AccessibilityTargetResolver.normalizeLabel(target),
            resources.displayMetrics.density
        ) ?: return null
        val node = resolved.node
        val bounds = resolved.bounds
        if (node.packageName?.toString() != packageName ||
            node.windowId != root.windowId ||
            !node.isVisibleToUser || !node.isEnabled || node.isPassword ||
            bounds.width() <= 0 || bounds.height() <= 0
        ) return null
        return AccessibilityLongPressTargetState(
            packageName = packageName,
            windowId = root.windowId,
            viewIdResourceName = node.viewIdResourceName,
            className = node.className?.toString().orEmpty(),
            left = bounds.left,
            top = bounds.top,
            right = bounds.right,
            bottom = bounds.bottom,
            selected = node.isSelected,
            checked = node.isChecked,
            focused = node.isFocused,
            accessibilityFocused = node.isAccessibilityFocused,
            // Accessibility does not expose an expansion state flag. A node that
            // offers ACTION_COLLAPSE is currently expanded; one that offers
            // ACTION_EXPAND is collapsed. Both are real, observable signals.
            expanded = node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_COLLAPSE },
            contextClickable = node.isContextClickable
        )
    }

    fun longPressVerifiedResult(
        target: String,
        callback: (ActionVerificationResult) -> Unit
    ) {
        val before = captureLongPressTargetState(target)
        if (before == null) {
            callback(
                VoiceTaskActionVerifier.classify(
                    actionAccepted = false,
                    postconditionVerified = null,
                    evidenceFresh = false,
                    evidenceSource = ActionEvidenceSource.NONE,
                    reasonCode = "LONG_PRESS_TARGET_STATE_UNAVAILABLE",
                    action = UniversalInteractionAction.LONG_PRESS
                )
            )
            return
        }
        actionVerifier().verifyAsyncResult(
            actionKind = UniversalInteractionAction.LONG_PRESS,
            delayMillis = 1_500L,
            dispatch = { expectedPackage, expectedSignature, completed ->
                interactionController.longPressByLabelAsync(target, expectedPackage, expectedSignature, completed)
            },
            callback = callback,
            requireSamePackage = true,
            observePostcondition = { _, observedPackage ->
                if (observedPackage != before.packageName) {
                    null
                } else {
                    val after = captureLongPressTargetState(target)
                    AccessibilityLongPressTargetStatePolicy.hasChanged(before, after)
                }
            },
            successEvidenceSource = ActionEvidenceSource.TARGET_STATE,
            successReasonCode = "LONG_PRESS_TARGET_STATE_CHANGED"
        )
    }

    fun longPressVerified(target: String, callback: (Boolean, Boolean) -> Unit) {
        longPressVerifiedResult(target) { callback(it.actionAccepted, it.isVerifiedSuccess) }
    }

    fun dragVerifiedResult(
        source: String,
        destination: String,
        callback: (ActionVerificationResult) -> Unit
    ) {
        val rootBefore = currentApplicationRoot()
        val packageBefore = rootBefore?.packageName?.toString().orEmpty()
        val signatureBefore = screenFingerprint()
        val before = rootBefore?.let {
            dragTargetPostconditionSnapshot(it, source, destination)
        }
        if (rootBefore == null || packageBefore.isBlank() || signatureBefore.isBlank() ||
            before == null
        ) {
            callback(
                VoiceTaskActionVerifier.classify(
                    false, null, false, ActionEvidenceSource.NONE,
                    "DRAG_TARGET_PRECONDITION_UNAVAILABLE", UniversalInteractionAction.DRAG
                )
            )
            return
        }

        interactionController.dragBetweenLabelsAsync(
            source, destination, packageBefore, signatureBefore
        ) { gestureCompleted ->
            if (!gestureCompleted) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        false, null, false, ActionEvidenceSource.NONE,
                        "DRAG_GESTURE_NOT_COMPLETED", UniversalInteractionAction.DRAG
                    )
                )
                return@dragBetweenLabelsAsync
            }
            val verify = Runnable {
                if (instance !== this) {
                    callback(
                        VoiceTaskActionVerifier.classify(
                            true, null, false, ActionEvidenceSource.NONE,
                            "DRAG_SERVICE_REPLACED_BEFORE_POSTCONDITION", UniversalInteractionAction.DRAG
                        )
                    )
                    return@Runnable
                }
                val rootAfter = currentApplicationRoot()
                val after = rootAfter?.let {
                    dragTargetPostconditionSnapshot(it, source, destination)
                }
                val sameScope = rootAfter != null &&
                    rootAfter.packageName?.toString() == before.packageName &&
                    rootAfter.windowId == before.windowId &&
                    after != null
                val moved = sameScope &&
                    AccessibilityDragPostconditionPolicy.hasMovedToDestination(before, after)
                callback(
                    VoiceTaskActionVerifier.classify(
                        actionAccepted = true,
                        postconditionVerified = if (moved) true else null,
                        evidenceFresh = sameScope,
                        evidenceSource = if (sameScope) ActionEvidenceSource.ELEMENT_BOUNDS else ActionEvidenceSource.NONE,
                        reasonCode = when {
                            moved -> "DRAG_SOURCE_REACHED_DESTINATION"
                            !sameScope -> "DRAG_POSTCONDITION_SCOPE_UNAVAILABLE"
                            else -> "DRAG_DESTINATION_NOT_CONFIRMED"
                        },
                        action = UniversalInteractionAction.DRAG
                    )
                )
            }
            if (!scrollHandler.postDelayed(verify, 750L)) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        true, null, false, ActionEvidenceSource.NONE,
                        "DRAG_POSTCONDITION_SCHEDULING_FAILED", UniversalInteractionAction.DRAG
                    )
                )
            }
        }
    }

    private fun dragTargetPostconditionSnapshot(
        root: AccessibilityNodeInfo,
        source: String,
        destination: String
    ): AccessibilityDragPostconditionSnapshot? {
        val packageName = root.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val sourceTarget = AccessibilityTargetResolver.resolveUnique(
            root, AccessibilityTargetResolver.normalizeLabel(source), resources.displayMetrics.density
        ) ?: return null
        val destinationTarget = AccessibilityTargetResolver.resolveUnique(
            root, AccessibilityTargetResolver.normalizeLabel(destination), resources.displayMetrics.density
        ) ?: return null
        val sourceNode = sourceTarget.node
        val destinationNode = destinationTarget.node
        if (sourceNode.packageName?.toString() != packageName ||
            destinationNode.packageName?.toString() != packageName ||
            sourceNode.windowId != root.windowId || destinationNode.windowId != root.windowId ||
            !sourceNode.isVisibleToUser || !sourceNode.isEnabled || sourceNode.isPassword ||
            !destinationNode.isVisibleToUser || !destinationNode.isEnabled || destinationNode.isPassword
        ) return null
        val sourceBounds = sourceTarget.bounds
        val destinationBounds = destinationTarget.bounds
        if (sourceBounds.width() <= 0 || sourceBounds.height() <= 0 ||
            destinationBounds.width() <= 0 || destinationBounds.height() <= 0 ||
            sourceBounds == destinationBounds ||
            sourceBounds.contains(destinationBounds.exactCenterX().toInt(), destinationBounds.exactCenterY().toInt())
        ) return null
        return AccessibilityDragPostconditionSnapshot(
            packageName = packageName,
            windowId = root.windowId,
            sourceViewId = sourceNode.viewIdResourceName?.takeIf { it.isNotBlank() },
            sourceClassName = sourceNode.className?.toString().orEmpty(),
            sourceLeft = sourceBounds.left,
            sourceTop = sourceBounds.top,
            sourceRight = sourceBounds.right,
            sourceBottom = sourceBounds.bottom,
            destinationViewId = destinationNode.viewIdResourceName?.takeIf { it.isNotBlank() },
            destinationClassName = destinationNode.className?.toString().orEmpty(),
            destinationLeft = destinationBounds.left,
            destinationTop = destinationBounds.top,
            destinationRight = destinationBounds.right,
            destinationBottom = destinationBounds.bottom
        )
    }

    fun dragVerified(source: String, destination: String, callback: (Boolean, Boolean) -> Unit) {
        dragVerifiedResult(source, destination) { callback(it.actionAccepted, it.isVerifiedSuccess) }
    }

    private val interactionController by lazy(LazyThreadSafetyMode.NONE) {
        AccessibilityInteractionController(this, ::screenFingerprint)
    }

    fun clickAnyLabel(labels: List<String>): Boolean =
        interactionController.clickAnyLabel(labels)

    fun clickOrdinal(index: Int): Boolean =
        interactionController.clickOrdinal(index)

    fun readInteractiveResults(): List<String> {
        val root = currentApplicationRoot() ?: return emptyList()
        return AccessibilityResultReader.read(
            root,
            resources.displayMetrics,
            screenFingerprint()
        )
    }

    private fun screenFingerprint(): String = ScreenFingerprint.create(currentApplicationRoot())

    private fun screenActionResult(
        action: UniversalInteractionAction,
        accepted: Boolean,
        changed: Boolean,
        reasonPrefix: String
    ): ActionVerificationResult = VoiceTaskActionVerifier.classify(
        actionAccepted = accepted,
        postconditionVerified = if (changed) true else null,
        evidenceFresh = accepted,
        evidenceSource = ActionEvidenceSource.ACCESSIBILITY_SCREEN_CHANGE,
        reasonCode = when {
            !accepted -> "${reasonPrefix}_REJECTED"
            changed -> "${reasonPrefix}_SCREEN_CHANGED"
            else -> "${reasonPrefix}_CHANGE_UNCONFIRMED"
        },
        action = action
    )

    fun scrollVerified(
        direction: SahabCommand.Direction,
        steps: Int,
        fraction: Float,
        callback: (Boolean, Boolean) -> Unit
    ) {
        scrollController.scrollVerified(direction, steps, fraction, callback)
    }

    fun scrollVerifiedResult(
        direction: SahabCommand.Direction,
        steps: Int,
        fraction: Float,
        callback: (ActionVerificationResult) -> Unit
    ) {
        val expectedPackage = currentApplicationRoot()?.packageName?.toString()
        val expectedSignature = screenFingerprint()
        if (expectedPackage.isNullOrBlank() || expectedSignature.isBlank()) {
            callback(
                VoiceTaskActionVerifier.classify(
                    actionAccepted = false,
                    postconditionVerified = null,
                    evidenceFresh = false,
                    evidenceSource = ActionEvidenceSource.NONE,
                    reasonCode = "NO_ACTIVE_SCROLL_TARGET",
                    action = UniversalInteractionAction.SCROLL
                )
            )
            return
        }
        scrollController.scrollVerified(
            direction, steps, fraction, expectedPackage, expectedSignature
        ) { accepted, changed ->
            callback(
                VoiceTaskActionVerifier.classify(
                    actionAccepted = accepted,
                    postconditionVerified = if (changed) true else null,
                    evidenceFresh = changed,
                    evidenceSource = if (changed) ActionEvidenceSource.SCROLL_POSITION else ActionEvidenceSource.NONE,
                    reasonCode = when {
                        !accepted -> "SCROLL_DISPATCH_REJECTED"
                        changed -> "SCROLL_POSITION_CHANGED"
                        else -> "SCROLL_POSITION_UNCONFIRMED"
                    },
                    action = UniversalInteractionAction.SCROLL
                )
            )
        }
    }

    fun performCustomScreenActionVerifiedResult(
        target: String,
        actionLabel: String,
        callback: (ActionVerificationResult) -> Unit
    ) {
        actionVerifier().verifyResult(
            actionKind = UniversalInteractionAction.CUSTOM_ACTION,
            delayMillis = 700L,
            action = { interactionController.performCustomAccessibilityAction(target, actionLabel) },
            callback = callback,
            requireSamePackage = true
        )
    }

    fun clickViewByIdVerifiedResult(
        viewId: String,
        callback: (ActionVerificationResult) -> Unit
    ) {
        val rootBefore = currentApplicationRoot()
        val packageBefore = rootBefore?.packageName?.toString().orEmpty()
        val signatureBefore = screenFingerprint()
        val before = rootBefore?.let { clickViewIdTargetStateSnapshot(it, viewId) }
        if (rootBefore == null || packageBefore.isBlank() || signatureBefore.isBlank() || before == null) {
            callback(
                VoiceTaskActionVerifier.classify(
                    false, null, false, ActionEvidenceSource.NONE,
                    "CLICK_VIEW_ID_PRECONDITION_UNAVAILABLE", UniversalInteractionAction.CLICK
                )
            )
            return
        }
        interactionController.clickByViewIdAsync(viewId, packageBefore, signatureBefore) { accepted ->
            completeClickTargetPostcondition(
                accepted = accepted,
                packageBefore = packageBefore,
                before = before,
                targetLabel = null,
                targetViewId = viewId,
                callback = callback
            )
        }
    }

    fun clickBoundsVerifiedResult(
        bounds: ScreenElementBounds,
        callback: (ActionVerificationResult) -> Unit
    ) {
        val rootBefore = currentApplicationRoot()
        val packageBefore = rootBefore?.packageName?.toString().orEmpty()
        val signatureBefore = screenFingerprint()
        val before = rootBefore?.let { clickBoundsTargetStateSnapshot(it, bounds) }
        if (rootBefore == null || packageBefore.isBlank() || signatureBefore.isBlank() ||
            !bounds.isValid || before == null
        ) {
            callback(
                VoiceTaskActionVerifier.classify(
                    false, null, false, ActionEvidenceSource.NONE,
                    "CLICK_BOUNDS_PRECONDITION_UNAVAILABLE", UniversalInteractionAction.CLICK
                )
            )
            return
        }
        interactionController.clickByBoundsAsync(bounds, packageBefore, signatureBefore) { accepted ->
            completeClickTargetPostcondition(
                accepted = accepted,
                packageBefore = packageBefore,
                before = before,
                targetLabel = null,
                targetViewId = null,
                targetBounds = bounds,
                callback = callback
            )
        }
    }

    private fun clickBoundsTargetStateSnapshot(
        root: AccessibilityNodeInfo,
        expected: ScreenElementBounds
    ): AccessibilityClickTargetSnapshot? {
        if (!expected.isValid) return null
        val packageName = root.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val matches = ArrayList<AccessibilityNodeInfo>(2)
        var visitedNodes = 0
        var traversalTruncated = false
        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (matches.size > 1 || !node.isVisibleToUser || !node.isEnabled || node.isPassword) return
            if (AccessibilityTargetTraversalPolicy.requiresAbort(
                    depth = depth, visitedNodes = visitedNodes, candidateCount = matches.size
                )
            ) {
                traversalTruncated = true
                return
            }
            visitedNodes++
            if (node.packageName?.toString() == packageName && node.isClickable) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.left == expected.left && rect.top == expected.top &&
                    rect.right == expected.right && rect.bottom == expected.bottom
                ) matches.add(node)
            }
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
                if (traversalTruncated || matches.size > 1) return
            }
        }
        collect(root, 0)
        if (traversalTruncated) return null
        val selected = matches.singleOrNull() ?: return null
        return clickNodeStateSnapshot(root, selected)
    }

    fun clickOrdinalVerifiedResult(
        index: Int,
        callback: (ActionVerificationResult) -> Unit
    ) {
        val rootBefore = currentApplicationRoot()
        val packageBefore = rootBefore?.packageName?.toString().orEmpty()
        val signatureBefore = screenFingerprint()
        val before = rootBefore?.let { clickOrdinalTargetStateSnapshot(it, index, signatureBefore) }
        if (rootBefore == null || packageBefore.isBlank() || signatureBefore.isBlank() || before == null) {
            callback(
                VoiceTaskActionVerifier.classify(
                    false, null, false, ActionEvidenceSource.NONE,
                    "CLICK_ORDINAL_PRECONDITION_UNAVAILABLE", UniversalInteractionAction.CLICK
                )
            )
            return
        }
        interactionController.clickOrdinalAsync(index, packageBefore, signatureBefore) { accepted ->
            completeClickTargetPostcondition(
                accepted = accepted,
                packageBefore = packageBefore,
                before = before,
                targetLabel = null,
                targetViewId = null,
                ordinal = index,
                callback = callback
            )
        }
    }

    private fun clickOrdinalTargetStateSnapshot(
        root: AccessibilityNodeInfo,
        index: Int,
        signature: String
    ): AccessibilityClickTargetSnapshot? {
        val node = AccessibilityOrdinalTargetResolver.resolve(
            root, index, resources.displayMetrics.density, signature
        ) ?: return null
        return clickNodeStateSnapshot(root, node)
    }

    private fun clickViewIdTargetStateSnapshot(
        root: AccessibilityNodeInfo,
        viewId: String
    ): AccessibilityClickTargetSnapshot? {
        val requestedId = viewId.trim().removePrefix("@id/").removePrefix("id/")
        if (requestedId.isBlank()) return null
        val qualifiedId = if (requestedId.contains(":id/")) requestedId
            else "${root.packageName}:id/$requestedId"
        val matches = try {
            root.findAccessibilityNodeInfosByViewId(qualifiedId)
        } catch (_: Exception) {
            emptyList()
        }.filter {
            it.packageName?.toString() == root.packageName?.toString() &&
                it.isVisibleToUser && it.isEnabled && !it.isPassword
        }
        val matched = matches.singleOrNull() ?: return null
        var target: AccessibilityNodeInfo? = matched
        var depth = 0
        while (target != null && depth < 8 &&
            !(target.isClickable && target.isEnabled && target.isVisibleToUser)
        ) {
            target = target.parent
            depth++
        }
        return clickNodeStateSnapshot(root, target ?: matched)
    }

    private fun clickNodeStateSnapshot(
        root: AccessibilityNodeInfo,
        node: AccessibilityNodeInfo
    ): AccessibilityClickTargetSnapshot? {
        val packageName = root.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return null
        if (node.packageName?.toString() != packageName || node.windowId != root.windowId ||
            !node.isVisibleToUser || !node.isEnabled || node.isPassword
        ) return null
        val bounds = Rect().also(node::getBoundsInScreen)
        if (bounds.width() <= 0 || bounds.height() <= 0) return null
        return AccessibilityClickTargetSnapshot(
            packageName, node.windowId, node.viewIdResourceName?.takeIf { it.isNotBlank() },
            node.className?.toString().orEmpty(), bounds.left, bounds.top, bounds.right, bounds.bottom,
            node.isCheckable, node.isChecked, node.isSelected, node.isFocused, node.isEnabled
        )
    }

    private fun completeClickTargetPostcondition(
        accepted: Boolean,
        packageBefore: String,
        before: AccessibilityClickTargetSnapshot,
        targetLabel: String?,
        targetViewId: String?,
        ordinal: Int? = null,
        targetBounds: ScreenElementBounds? = null,
        callback: (ActionVerificationResult) -> Unit
    ) {
        if (!accepted) {
            callback(
                VoiceTaskActionVerifier.classify(
                    false, null, false, ActionEvidenceSource.NONE,
                    "CLICK_DISPATCH_REJECTED", UniversalInteractionAction.CLICK
                )
            )
            return
        }
        val verification = Runnable {
            if (instance !== this) {
                callback(VoiceTaskActionVerifier.classify(
                    true, null, false, ActionEvidenceSource.NONE,
                    "CLICK_SERVICE_REPLACED_BEFORE_POSTCONDITION", UniversalInteractionAction.CLICK
                ))
                return@Runnable
            }
            val rootAfter = currentApplicationRoot()
            val packageAfter = rootAfter?.packageName?.toString()
            val after = if (rootAfter != null && packageAfter == packageBefore) {
                when {
                    targetBounds != null -> clickBoundsTargetStateSnapshot(rootAfter, targetBounds)
                    ordinal != null -> clickOrdinalTargetStateSnapshot(rootAfter, ordinal, screenFingerprint())
                    !targetViewId.isNullOrBlank() -> clickViewIdTargetStateSnapshot(rootAfter, targetViewId)
                    !targetLabel.isNullOrBlank() -> clickTargetStateSnapshot(rootAfter, targetLabel)
                    else -> null
                }
            } else null
            val sameScope = rootAfter != null && packageAfter == before.packageName &&
                rootAfter.windowId == before.windowId
            val verified = AccessibilityClickPostconditionPolicy.hasChanged(before, after)
            callback(
                VoiceTaskActionVerifier.classify(
                    true, if (verified) true else null,
                    sameScope && after != null,
                    if (sameScope && after != null) ActionEvidenceSource.TARGET_STATE else ActionEvidenceSource.NONE,
                    when {
                        verified -> "CLICK_TARGET_STATE_CHANGED"
                        !sameScope -> "CLICK_TARGET_SCOPE_CHANGED"
                        after == null -> "CLICK_TARGET_POSTCONDITION_UNAVAILABLE"
                        else -> "CLICK_TARGET_STATE_UNCHANGED"
                    },
                    UniversalInteractionAction.CLICK
                )
            )
        }
        if (!scrollHandler.postDelayed(verification, 700L)) {
            callback(VoiceTaskActionVerifier.classify(
                true, null, false, ActionEvidenceSource.NONE,
                "CLICK_POSTCONDITION_SCHEDULING_FAILED", UniversalInteractionAction.CLICK
            ))
        }
    }

    fun clickOrdinalVerified(index: Int, callback: (Boolean, Boolean) -> Unit) {
        val before = screenFingerprint()
        val packageName = currentApplicationRoot()?.packageName?.toString().orEmpty()
        val targetLabel = ScreenResultMemory.resolve(packageName, before, index)
        val accepted = clickOrdinal(index)
        if (!accepted) { callback(false, false); return }
        if (!scrollHandler.postDelayed({
            if (instance !== this) {
                callback(true, false)
                return@postDelayed
            }
            val after = screenFingerprint()
            val afterPackage = currentApplicationRoot()?.packageName?.toString()
            val changed = AccessibilityActionEvidencePolicy.isVerifiedScreenChange(
                beforeSignature = before,
                afterSignature = after,
                beforePackage = packageName,
                afterPackage = afterPackage,
                requireSamePackage = true
            )
            if (afterPackage == packageName && !changed && targetLabel != null) {
                ScreenResultMemory.rememberTarget(packageName, after, targetLabel)
            }
            callback(true, changed)
        }, 700L)) {
            // The click may already have happened; report accepted but unverified.
            callback(true, false)
        }
    }

    fun clickLabelVerified(target: String, callback: (Boolean, Boolean) -> Unit) {
        val before = screenFingerprint()
        val packageName = currentApplicationRoot()?.packageName?.toString().orEmpty()
        if (packageName.isBlank() || target.isBlank()) {
            callback(false, false)
            return
        }
        if (clickByLabel(target)) {
            completeVerifiedTap(before, packageName, target, callback)
            return
        }

        // A spoken target must not depend on the user first asking for a
        // separate "read screen" operation. Capture and OCR the current app
        // automatically, then let AccessibilityOcrTargetMapper bind the text
        // to one live clickable node. OCR coordinates alone never authorize
        // a tap; the mapper rechecks the current node bounds and uniqueness.
        screenReader.readWithOcr(callback = {
            if (instance !== this) {
                callback(false, false)
                return@readWithOcr
            }
            val currentRoot = currentApplicationRoot()
            val currentPackage = currentRoot?.packageName?.toString().orEmpty()
            val currentSignature = screenFingerprint()
            if (currentPackage != packageName || currentSignature.isBlank() ||
                currentSignature != before
            ) {
                callback(false, false)
                return@readWithOcr
            }
            if (clickByLabel(target)) {
                completeVerifiedTap(before, packageName, target, callback)
            } else {
                callback(false, false)
            }
        })
    }

    private fun completeVerifiedTap(
        before: String,
        packageName: String,
        target: String,
        callback: (Boolean, Boolean) -> Unit
    ) {
        if (!scrollHandler.postDelayed({
            if (instance !== this) {
                callback(true, false)
                return@postDelayed
            }
            val after = screenFingerprint()
            val afterPackage = currentApplicationRoot()?.packageName?.toString()
            val changed = AccessibilityActionEvidencePolicy.isVerifiedScreenChange(
                beforeSignature = before,
                afterSignature = after,
                beforePackage = packageName,
                afterPackage = afterPackage,
                requireSamePackage = true
            )
            if (afterPackage == packageName && !changed) {
                ScreenResultMemory.rememberTarget(packageName, after, target)
            }
            callback(true, changed)
        }, 700L)) {
            // The tap may already have happened; report accepted but unverified.
            callback(true, false)
        }
    }

    fun clickLabelVerifiedResult(
        target: String,
        expectedPackage: String? = null,
        expectedScreenSignature: String? = null,
        callback: (ActionVerificationResult) -> Unit
    ) {
        val rootBefore = currentApplicationRoot()
        val packageBefore = rootBefore?.packageName?.toString().orEmpty()
        val signatureBefore = screenFingerprint()
        val before = rootBefore?.let { clickTargetStateSnapshot(it, target) }
        if (rootBefore == null || packageBefore.isBlank() || signatureBefore.isBlank() ||
            (!expectedPackage.isNullOrBlank() && packageBefore != expectedPackage) ||
            (!expectedScreenSignature.isNullOrBlank() && signatureBefore != expectedScreenSignature) ||
            before == null
        ) {
            callback(
                VoiceTaskActionVerifier.classify(
                    actionAccepted = false,
                    postconditionVerified = null,
                    evidenceFresh = false,
                    evidenceSource = ActionEvidenceSource.NONE,
                    reasonCode = "CLICK_TARGET_PRECONDITION_UNAVAILABLE",
                    action = UniversalInteractionAction.CLICK
                )
            )
            return
        }

        interactionController.clickByLabelAsync(target, packageBefore, signatureBefore) { accepted ->
            if (!accepted) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        actionAccepted = false,
                        postconditionVerified = null,
                        evidenceFresh = false,
                        evidenceSource = ActionEvidenceSource.NONE,
                        reasonCode = "CLICK_DISPATCH_REJECTED",
                        action = UniversalInteractionAction.CLICK
                    )
                )
                return@clickByLabelAsync
            }

            val verification = Runnable {
                if (instance !== this) {
                    callback(
                        VoiceTaskActionVerifier.classify(
                            actionAccepted = true,
                            postconditionVerified = null,
                            evidenceFresh = false,
                            evidenceSource = ActionEvidenceSource.NONE,
                            reasonCode = "CLICK_SERVICE_REPLACED_BEFORE_POSTCONDITION",
                            action = UniversalInteractionAction.CLICK
                        )
                    )
                    return@Runnable
                }
                val rootAfter = currentApplicationRoot()
                val packageAfter = rootAfter?.packageName?.toString()
                val after = if (rootAfter != null && packageAfter == packageBefore) {
                    clickTargetStateSnapshot(rootAfter, target)
                } else null
                val verified = AccessibilityClickPostconditionPolicy.hasChanged(before, after)
                val sameScope = rootAfter != null &&
                    packageAfter == before.packageName &&
                    rootAfter.windowId == before.windowId
                callback(
                    VoiceTaskActionVerifier.classify(
                        actionAccepted = true,
                        postconditionVerified = if (verified) true else null,
                        evidenceFresh = sameScope && after != null,
                        evidenceSource = if (sameScope && after != null) {
                            ActionEvidenceSource.TARGET_STATE
                        } else {
                            ActionEvidenceSource.NONE
                        },
                        reasonCode = when {
                            verified -> "CLICK_TARGET_STATE_CHANGED"
                            !sameScope -> "CLICK_TARGET_SCOPE_CHANGED"
                            after == null -> "CLICK_TARGET_POSTCONDITION_UNAVAILABLE"
                            else -> "CLICK_TARGET_STATE_UNCHANGED"
                        },
                        action = UniversalInteractionAction.CLICK
                    )
                )
            }
            if (!scrollHandler.postDelayed(verification, 700L)) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        actionAccepted = true,
                        postconditionVerified = null,
                        evidenceFresh = false,
                        evidenceSource = ActionEvidenceSource.NONE,
                        reasonCode = "CLICK_POSTCONDITION_SCHEDULING_FAILED",
                        action = UniversalInteractionAction.CLICK
                    )
                )
            }
        }
    }

    private fun clickTargetStateSnapshot(
        root: AccessibilityNodeInfo,
        target: String
    ): AccessibilityClickTargetSnapshot? {
        val packageName = root.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val resolved = AccessibilityTargetResolver.resolveUnique(
            root,
            AccessibilityTargetResolver.normalizeLabel(target),
            resources.displayMetrics.density
        ) ?: return null
        val node = resolved.node
        if (node.packageName?.toString() != packageName || node.windowId != root.windowId ||
            !node.isVisibleToUser || !node.isEnabled || node.isPassword
        ) return null
        return AccessibilityClickTargetSnapshot(
            packageName = packageName,
            windowId = node.windowId,
            viewId = node.viewIdResourceName?.takeIf { it.isNotBlank() },
            className = node.className?.toString().orEmpty(),
            left = resolved.bounds.left,
            top = resolved.bounds.top,
            right = resolved.bounds.right,
            bottom = resolved.bounds.bottom,
            checkable = node.isCheckable,
            checked = node.isChecked,
            selected = node.isSelected,
            focused = node.isFocused,
            enabled = node.isEnabled
        )
    }

    /**
     * Waits for a uniquely resolvable live target, then starts the normal
     * click-and-verification transaction. Each poll obtains a new root and
     * discards the resolved node immediately; no AccessibilityNodeInfo is
     * retained across delays.
     */
    fun clickLabelWhenAvailableVerifiedResult(
        target: String,
        expectedPackage: String? = null,
        timeoutMillis: Long = AccessibilityTargetWaitPolicy.DEFAULT_TIMEOUT_MILLIS,
        pollIntervalMillis: Long = AccessibilityTargetWaitPolicy.DEFAULT_POLL_INTERVAL_MILLIS,
        callback: (ActionVerificationResult) -> Unit
    ) {
        var pinnedPackage = expectedPackage?.takeIf { it.isNotBlank() }
        val wanted = AccessibilityTargetResolver.normalizeLabel(target)
        if (wanted.length < 2) {
            callback(
                VoiceTaskActionVerifier.classify(
                    actionAccepted = false,
                    postconditionVerified = null,
                    evidenceFresh = false,
                    evidenceSource = ActionEvidenceSource.NONE,
                    reasonCode = "ACCESSIBILITY_TARGET_QUERY_INVALID",
                    action = UniversalInteractionAction.CLICK
                )
            )
            return
        }

        val timeout = AccessibilityTargetWaitPolicy.timeoutMillis(timeoutMillis)
        val interval = AccessibilityTargetWaitPolicy.pollIntervalMillis(pollIntervalMillis)
        val deadline = SystemClock.uptimeMillis() + timeout
        val completed = java.util.concurrent.atomic.AtomicBoolean(false)

        lateinit var poll: Runnable
        lateinit var cancelWait: () -> Unit
        fun finish(result: ActionVerificationResult) {
            if (completed.compareAndSet(false, true)) {
                scrollHandler.removeCallbacks(poll)
                pendingTargetWaitCancellations.remove(cancelWait)
                callback(result)
            }
        }
        cancelWait = {
            finish(
                VoiceTaskActionVerifier.classify(
                    actionAccepted = false,
                    postconditionVerified = null,
                    evidenceFresh = false,
                    evidenceSource = ActionEvidenceSource.NONE,
                    reasonCode = "ACCESSIBILITY_TARGET_WAIT_CANCELLED",
                    action = UniversalInteractionAction.CLICK
                )
            )
        }
        poll = Runnable {
            if (instance !== this) {
                finish(
                    VoiceTaskActionVerifier.classify(
                        actionAccepted = false,
                        postconditionVerified = null,
                        evidenceFresh = false,
                        evidenceSource = ActionEvidenceSource.NONE,
                        reasonCode = "ACCESSIBILITY_SERVICE_UNAVAILABLE_DURING_WAIT",
                        action = UniversalInteractionAction.CLICK
                    )
                )
                return@Runnable
            }

            // Always reacquire the active application root and resolve from
            // that tree. The result is used only as a Boolean readiness check.
            val root = currentApplicationRoot()
            val livePackage = root?.packageName?.toString()
            // If the caller had no package snapshot, pin to the first live
            // application root and never follow a later foreground app.
            if (pinnedPackage.isNullOrBlank() && !livePackage.isNullOrBlank()) {
                pinnedPackage = livePackage
            }
            val found = root != null &&
                !livePackage.isNullOrBlank() &&
                AccessibilityTargetWaitPolicy.matchesExpectedPackage(pinnedPackage, livePackage) &&
                AccessibilityTargetResolver.resolveUnique(
                    root,
                    wanted,
                    resources.displayMetrics.density
                ) != null

            if (found) {
                // The readiness probe is not the click. Start the established
                // transaction, which captures its own baseline and resolves
                // the target again immediately before dispatch.
                if (completed.compareAndSet(false, true)) {
                    scrollHandler.removeCallbacks(poll)
                    pendingTargetWaitCancellations.remove(cancelWait)
                    clickLabelVerifiedResult(target, expectedPackage = pinnedPackage, callback = callback)
                }
                return@Runnable
            }

            if (android.os.SystemClock.uptimeMillis() >= deadline) {
                finish(
                    VoiceTaskActionVerifier.classify(
                        actionAccepted = false,
                        postconditionVerified = null,
                        evidenceFresh = false,
                        evidenceSource = ActionEvidenceSource.NONE,
                        reasonCode = "ACCESSIBILITY_TARGET_WAIT_TIMEOUT",
                        action = UniversalInteractionAction.CLICK
                    )
                )
                return@Runnable
            }
            if (!scrollHandler.postDelayed(poll, interval)) {
                finish(
                    VoiceTaskActionVerifier.classify(
                        actionAccepted = false,
                        postconditionVerified = null,
                        evidenceFresh = false,
                        evidenceSource = ActionEvidenceSource.NONE,
                        reasonCode = "ACCESSIBILITY_TARGET_WAIT_SCHEDULING_FAILED",
                        action = UniversalInteractionAction.CLICK
                    )
                )
            }
        }
        pendingTargetWaitCancellations.add(cancelWait)
        if (!scrollHandler.post(poll)) {
            finish(
                VoiceTaskActionVerifier.classify(
                    actionAccepted = false,
                    postconditionVerified = null,
                    evidenceFresh = false,
                    evidenceSource = ActionEvidenceSource.NONE,
                    reasonCode = "ACCESSIBILITY_TARGET_WAIT_SCHEDULING_FAILED",
                    action = UniversalInteractionAction.CLICK
                )
            )
        }
    }

    fun clickReferenceVerifiedResult(callback: (ActionVerificationResult) -> Unit) {
        val root = currentApplicationRoot()
        val packageName = root?.packageName?.toString().orEmpty()
        val target = ScreenResultMemory.resolveReference(packageName, screenFingerprint())
        if (target.isNullOrBlank()) {
            callback(
                VoiceTaskActionVerifier.classify(
                    actionAccepted = false,
                    postconditionVerified = null,
                    evidenceFresh = false,
                    evidenceSource = ActionEvidenceSource.NONE,
                    reasonCode = "REFERENCE_TARGET_NOT_FOUND",
                    action = UniversalInteractionAction.CLICK
                )
            )
            return
        }
        clickLabelVerifiedResult(target, callback = callback)
    }

    fun clickReferenceVerified(callback: (Boolean, Boolean) -> Unit) {
        val root = currentApplicationRoot() ?: run { callback(false, false); return }
        val packageName = root.packageName?.toString().orEmpty()
        val target = ScreenResultMemory.resolveReference(packageName, screenFingerprint())
        if (target.isNullOrBlank()) { callback(false, false); return }
        clickLabelVerified(target, callback)
    }

    fun submitSearch(
        expectedText: String,
        expectedPackage: String,
        expectedTarget: InteractionTargetSnapshot
    ): Boolean = interactionController.submitSearch(expectedText, expectedPackage, expectedTarget)

    fun typeIntoSearchField(value: String): Boolean =
        interactionController.typeIntoSearchField(value)

    internal fun typeIntoSearchFieldTransaction(
        value: String,
        expectedPackage: String
    ): UniversalInteractionResult =
        interactionController.typeIntoSearchFieldTransaction(value, expectedPackage)

    fun dragBetweenLabels(source: String, destination: String): Boolean =
        interactionController.dragBetweenLabels(source, destination)

    fun longPressByLabel(target: String): Boolean =
        interactionController.longPressByLabel(target)

    fun dismissKeyboard(): Boolean {
        if (!hasFocusedTextField()) return false
        return performGlobalAction(GLOBAL_ACTION_BACK)
    }

    fun copyFocusedText(): Boolean =
        copyFocusedTextTransaction().isVerifiedSuccess

    internal fun copyFocusedTextTransaction(): UniversalInteractionResult =
        AccessibilityClipboardController(this).copyFocusedTextTransaction()

    fun copyChatGptCodeBlock(): Boolean =
        copyChatGptCodeBlockTransaction().isVerifiedSuccess

    internal fun copyChatGptCodeBlockTransaction(): UniversalInteractionResult =
        AccessibilityClipboardController(this).copyChatGptCodeBlockTransaction()

    fun pasteIntoFocusedField(): Boolean =
        pasteIntoFocusedFieldTransaction().isVerifiedSuccess

    internal fun pasteIntoFocusedFieldTransaction(): UniversalInteractionResult =
        AccessibilityClipboardController(this).pasteIntoFocusedFieldTransaction()

    fun selectTextRangeInFocusedField(startText: String, endText: String): Boolean =
        selectTextRangeInFocusedFieldTransaction(startText, endText).isVerifiedSuccess

    internal fun selectTextRangeInFocusedFieldTransaction(
        startText: String,
        endText: String
    ): UniversalInteractionResult =
        textEditingController.selectTextRangeTransaction(startText, endText)

    fun selectAllInFocusedField(): Boolean =
        selectAllInFocusedFieldTransaction().isVerifiedSuccess

    internal fun selectAllInFocusedFieldTransaction(): UniversalInteractionResult =
        textEditingController.selectAllTransaction()

    /**
     * Restored compatibility with the original SAHAB APK: resolve a resource view ID
     * and click only when it identifies one unambiguous, visible and enabled target.
     */
    fun clickByViewId(viewId: String): Boolean =
        interactionController.clickByViewId(viewId)

    fun clickByLabel(target: String): Boolean =
        interactionController.clickByLabel(target)

    /** Execute a labeled custom action declared by the active app's live Accessibility node. */
    fun performCustomAccessibilityAction(target: String, actionLabel: String): Boolean =
        interactionController.performCustomAccessibilityAction(target, actionLabel)

    private val textEditingController by lazy(LazyThreadSafetyMode.NONE) {
        AccessibilityTextEditingController(this)
    }

    fun typeIntoFocusedField(value: String): Boolean =
        textEditingController.typeIntoFocusedField(value)

    internal fun typeIntoFocusedFieldTransaction(
        value: String,
        expectedPackage: String
    ): UniversalInteractionResult =
        textEditingController.typeIntoFocusedFieldTransaction(value, expectedPackage)

    fun deletePreviousWordInFocusedField(): Boolean =
        deletePreviousWordInFocusedFieldTransaction().isVerifiedSuccess

    internal fun deletePreviousWordInFocusedFieldTransaction(): UniversalInteractionResult =
        textEditingController.deletePreviousWordTransaction()

    fun deleteSelectionInFocusedField(): Boolean =
        deleteSelectionInFocusedFieldTransaction().isVerifiedSuccess

    internal fun deleteSelectionInFocusedFieldTransaction(): UniversalInteractionResult =
        textEditingController.deleteSelectionTransaction()

    fun clearFocusedField(): Boolean =
        clearFocusedFieldTransaction().isVerifiedSuccess

    internal fun clearFocusedFieldTransaction(): UniversalInteractionResult =
        textEditingController.clearFocusedFieldTransaction()

    fun insertNewLineInFocusedField(): Boolean =
        insertNewLineInFocusedFieldTransaction().isVerifiedSuccess

    internal fun insertNewLineInFocusedFieldTransaction(): UniversalInteractionResult =
        textEditingController.insertNewLineTransaction()

    fun replaceTextInFocusedField(oldText: String, newText: String): Boolean =
        replaceTextInFocusedFieldTransaction(oldText, newText).isVerifiedSuccess

    internal fun replaceTextInFocusedFieldTransaction(oldText: String, newText: String): UniversalInteractionResult =
        textEditingController.replaceTextTransaction(oldText, newText)

    fun undoLastTextEdit(): Boolean =
        undoLastTextEditTransaction().isVerifiedSuccess

    internal fun undoLastTextEditTransaction(): UniversalInteractionResult =
        textEditingController.undoLastTextEditTransaction()

    fun typeIntoMessageField(value: String, expectedPackage: String): Boolean =
        textEditingController.typeIntoMessageField(value, expectedPackage)

    internal fun typeIntoMessageFieldTransaction(
        value: String,
        expectedPackage: String
    ): UniversalInteractionResult =
        textEditingController.typeIntoMessageFieldTransaction(value, expectedPackage)

    fun screenContainsText(expected: String): Boolean =
        textEditingController.screenContainsText(expected)

    fun visibleTextMatchCount(expected: String): Int? =
        textEditingController.visibleTextMatchCount(expected)

    fun appendToFocusedField(value: String): Boolean =
        textEditingController.appendToFocusedField(value)

    internal fun appendToFocusedFieldTransaction(
        value: String,
        expectedTarget: InteractionTargetSnapshot? = null
    ): UniversalInteractionResult =
        textEditingController.appendToFocusedFieldTransaction(value, expectedTarget)

    fun hasFocusedTextField(): Boolean =
        textEditingController.hasFocusedTextField()

    private fun readFocusedFieldText(): String? =
        textEditingController.readFocusedFieldText()

    fun typeIntoFocusedFieldVerified(value: String): Pair<Boolean, String?> =
        textEditingController.typeIntoFocusedFieldVerified(value)

    fun currentModalState(): ModalState =
        AccessibilityWindowStateReader.currentModalState(rootInActiveWindow)

    fun activePackageName(): String? =
        AccessibilityWindowStateReader.activePackageName(currentApplicationRoot())

    private fun activeWebUrl(): String? {
        val root = currentApplicationRoot() ?: return null
        val packageName = root.packageName?.toString().orEmpty()
        val browserPackages = setOf(
            "com.android.chrome", "com.google.android.apps.chrome",
            "com.sec.android.app.sbrowser", "com.android.browser",
            "org.mozilla.firefox", "org.mozilla.firefox_beta",
            "com.brave.browser", "com.microsoft.emmx", "com.opera.browser",
            "com.vivaldi.browser", "com.duckduckgo.mobile.android",
            "com.yandex.browser", "com.heytap.browser", "com.oplus.browser"
        )
        if (packageName !in browserPackages) return null

        val candidates = mutableListOf<Pair<Int, String>>()
        val pending = java.util.ArrayDeque<AccessibilityNodeInfo>()
        pending.add(root)
        var visited = 0
        while (pending.isNotEmpty() && visited < 500) {
            val node = pending.removeFirst()
            visited++
            val viewId = node.viewIdResourceName.orEmpty().lowercase()
            val preferred = listOf("url", "address", "location", "omnibox").any(viewId::contains)
            val values = listOf(
                node.text?.toString().orEmpty(),
                node.contentDescription?.toString().orEmpty()
            )
            values.forEach { raw ->
                val value = raw.trim().take(2048)
                if (value.isNotBlank() && preferred) {
                    val normalized = when {
                        value.startsWith("https://", true) -> value
                        value.startsWith("www.", true) || Regex("^[a-z0-9.-]+\\.[a-z]{2,}(/.*)?$", RegexOption.IGNORE_CASE).matches(value) ->
                            "https://$value"
                        else -> ""
                    }
                    val uri = runCatching { android.net.Uri.parse(normalized) }.getOrNull()
                    if (uri != null && uri.scheme == "https" &&
                        !uri.host.isNullOrBlank()
                    ) {
                        candidates.add((if (preferred) 100 else 10) to uri.toString())
                    }
                }
            }
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(pending::addLast)
            }
        }
        return candidates.maxByOrNull { it.first }?.second
    }

    fun isPackageForeground(packageName: String): Boolean =
        AccessibilityWindowStateReader.isPackageForeground(currentApplicationRoot(), packageName)

    fun hasExternalWindow(): Boolean =
        AccessibilityWindowStateReader.hasExternalWindow(
            currentApplicationRoot(),
            applicationContext.packageName
        )

    /**
     * Send only from a non-empty, focused, non-password editor in another app.
     * Resolve one explicit Send control in the same active window; never use
     * fuzzy OCR matching or generic "Submit" labels for an irreversible action.
     */
    fun sendCurrentMessageResult(
        expectedPackage: String,
        expectedText: String
    ): ActionVerificationResult =
        AccessibilityMessageSender(this).sendCurrentMessageResult(expectedPackage, expectedText)

    fun sendCurrentMessage(
        expectedPackage: String,
        expectedText: String
    ): Boolean = AccessibilityMessageSender(this).sendCurrentMessage(expectedPackage, expectedText)

    fun controlMedia(action: SahabCommand.MediaAction): Boolean {
        val labels = when (action) {
            SahabCommand.MediaAction.PLAY -> listOf("تشغيل الفيديو", "استئناف", "تشغيل", "Play", "Resume")
            SahabCommand.MediaAction.PAUSE -> listOf("إيقاف مؤقت", "إيقاف الفيديو", "إيقاف", "Pause")
            SahabCommand.MediaAction.NEXT_TRACK -> listOf("التالي", "الأغنية التالية", "المقطع التالي", "Next", "Next track")
            SahabCommand.MediaAction.PREVIOUS_TRACK -> listOf("السابق", "الأغنية السابقة", "المقطع السابق", "Previous", "Previous track")
            SahabCommand.MediaAction.MUTE -> listOf("كتم الصوت", "Mute")
            SahabCommand.MediaAction.UNMUTE -> listOf("إلغاء كتم الصوت", "تشغيل الصوت", "Unmute")
        }
        return labels.any { clickByLabel(it) }
    }

    fun launchPackage(packageName: String): Boolean =
        AccessibilityAppLauncher.launchPackage(this, packageName)

    fun launchExternalIntent(intent: android.content.Intent): Boolean =
        AccessibilityAppLauncher.launchIntent(this, intent)

    companion object {
        @Volatile private var instance: SahabAccessibilityService? = null
        @Deprecated("Use scrollCurrentScreenVerifiedResult; this synchronous API cannot verify completion.")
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
        fun scrollCurrentScreenVerifiedResult(
            direction: SahabCommand.Direction,
            steps: Int,
            fraction: Float,
            callback: (ActionVerificationResult) -> Unit
        ) {
            val service = instance
            if (service == null) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        false, null, false, ActionEvidenceSource.NONE,
                        "ACCESSIBILITY_SERVICE_UNAVAILABLE", UniversalInteractionAction.SCROLL
                    )
                )
            } else service.scrollVerifiedResult(direction, steps, fraction, callback)
        }
        fun navigate(action: SahabCommand.Navigation): Boolean = instance?.performNavigation(action) ?: false
        fun navigateVerified(action: SahabCommand.Navigation, callback: (Boolean, Boolean) -> Unit) {
            val service = instance
            if (service == null) callback(false, false) else service.performNavigationVerified(action, callback)
        }
        fun navigateVerifiedResult(
            action: SahabCommand.Navigation,
            callback: (ActionVerificationResult) -> Unit
        ) {
            val service = instance
            if (service == null) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        actionAccepted = false,
                        postconditionVerified = null,
                        evidenceFresh = false,
                        evidenceSource = ActionEvidenceSource.NONE,
                        reasonCode = "ACCESSIBILITY_SERVICE_UNAVAILABLE",
                        action = UniversalInteractionAction.NAVIGATE
                    )
                )
            } else service.performNavigationVerifiedResult(action, callback)
        }
        fun longPressScreenElementVerified(target: String, callback: (Boolean, Boolean) -> Unit) {
            val service = instance
            if (service == null) callback(false, false) else service.longPressVerified(target, callback)
        }
        fun longPressScreenElementVerifiedResult(
            target: String,
            callback: (ActionVerificationResult) -> Unit
        ) {
            val service = instance
            if (service == null) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        actionAccepted = false,
                        postconditionVerified = null,
                        evidenceFresh = false,
                        evidenceSource = ActionEvidenceSource.NONE,
                        reasonCode = "ACCESSIBILITY_SERVICE_UNAVAILABLE",
                        action = UniversalInteractionAction.LONG_PRESS
                    )
                )
            } else service.longPressVerifiedResult(target, callback)
        }
        fun dragScreenElementsVerified(source: String, destination: String, callback: (Boolean, Boolean) -> Unit) {
            val service = instance
            if (service == null) callback(false, false) else service.dragVerified(source, destination, callback)
        }
        fun dragScreenElementsVerifiedResult(
            source: String,
            destination: String,
            callback: (ActionVerificationResult) -> Unit
        ) {
            val service = instance
            if (service == null) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        actionAccepted = false,
                        postconditionVerified = null,
                        evidenceFresh = false,
                        evidenceSource = ActionEvidenceSource.NONE,
                        reasonCode = "ACCESSIBILITY_SERVICE_UNAVAILABLE",
                        action = UniversalInteractionAction.DRAG
                    )
                )
            } else service.dragVerifiedResult(source, destination, callback)
        }
        fun clickAnyScreenElement(labels: List<String>): Boolean = instance?.clickAnyLabel(labels) ?: false
        fun clickScreenOrdinal(index: Int): Boolean = instance?.clickOrdinal(index) ?: false
        fun clickScreenOrdinalVerified(index: Int, callback: (Boolean, Boolean) -> Unit) {
            val service = instance
            if (service == null) callback(false, false) else service.clickOrdinalVerified(index, callback)
        }
        fun clickScreenOrdinalVerifiedResult(
            index: Int,
            callback: (ActionVerificationResult) -> Unit
        ) {
            val service = instance
            if (service == null) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        false, null, false, ActionEvidenceSource.NONE,
                        "ACCESSIBILITY_SERVICE_UNAVAILABLE", UniversalInteractionAction.CLICK
                    )
                )
            } else service.clickOrdinalVerifiedResult(index, callback)
        }
        fun clickScreenElementVerified(target: String, callback: (Boolean, Boolean) -> Unit) {
            val service = instance
            if (service == null) callback(false, false) else service.clickLabelVerified(target, callback)
        }
        fun clickScreenElementWhenAvailableVerifiedResult(
            target: String,
            expectedPackage: String? = null,
            timeoutMillis: Long = AccessibilityTargetWaitPolicy.DEFAULT_TIMEOUT_MILLIS,
            callback: (ActionVerificationResult) -> Unit
        ) {
            val service = instance
            if (service == null) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        false, null, false, ActionEvidenceSource.NONE,
                        "ACCESSIBILITY_SERVICE_UNAVAILABLE", UniversalInteractionAction.CLICK
                    )
                )
            } else service.clickLabelWhenAvailableVerifiedResult(
                target = target,
                expectedPackage = expectedPackage,
                timeoutMillis = timeoutMillis,
                callback = callback
            )
        }
        fun clickScreenElementVerifiedResult(
            target: String,
            expectedPackage: String? = null,
            expectedScreenSignature: String? = null,
            callback: (ActionVerificationResult) -> Unit
        ) {
            val service = instance
            if (service == null) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        false, null, false, ActionEvidenceSource.NONE,
                        "ACCESSIBILITY_SERVICE_UNAVAILABLE", UniversalInteractionAction.CLICK
                    )
                )
            } else service.clickLabelVerifiedResult(
                target, expectedPackage, expectedScreenSignature, callback
            )
        }
        fun clickLastVerifiedTarget(callback: (Boolean, Boolean) -> Unit) {
            val service = instance
            if (service == null) callback(false, false) else service.clickReferenceVerified(callback)
        }
        fun clickLastVerifiedTargetResult(callback: (ActionVerificationResult) -> Unit) {
            val service = instance
            if (service == null) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        false, null, false, ActionEvidenceSource.NONE,
                        "ACCESSIBILITY_SERVICE_UNAVAILABLE", UniversalInteractionAction.CLICK
                    )
                )
            } else service.clickReferenceVerifiedResult(callback)
        }
        fun typeSearchText(value: String): Boolean = instance?.typeIntoSearchField(value) ?: false
        internal fun typeSearchTextTransaction(
            value: String,
            expectedPackage: String
        ): UniversalInteractionResult? =
            instance?.typeIntoSearchFieldTransaction(value, expectedPackage)
        fun submitSearch(
            expectedText: String,
            expectedPackage: String,
            expectedTarget: InteractionTargetSnapshot
        ): Boolean = instance?.submitSearch(expectedText, expectedPackage, expectedTarget) ?: false
        fun readScreen(): String = instance?.readCurrentScreen() ?: "خدمة إمكانية الوصول غير مفعلة."
        fun readInteractiveResults(): List<String> = instance?.readInteractiveResults() ?: emptyList()
        fun readScreenWithOcr(callback: (String) -> Unit) {
            val service = instance
            if (service == null) callback("خدمة إمكانية الوصول غير مفعلة.")
            else service.readCurrentScreenWithOcr(callback)
        }
        fun clickScreenElement(target: String): Boolean = instance?.clickByLabel(target) ?: false
        fun performCustomScreenAction(target: String, actionLabel: String): Boolean =
            instance?.performCustomAccessibilityAction(target, actionLabel) ?: false
        fun performCustomScreenActionVerifiedResult(
            target: String,
            actionLabel: String,
            callback: (ActionVerificationResult) -> Unit
        ) {
            val service = instance
            if (service == null) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        false, null, false, ActionEvidenceSource.NONE,
                        "ACCESSIBILITY_SERVICE_UNAVAILABLE", UniversalInteractionAction.CUSTOM_ACTION
                    )
                )
            } else service.performCustomScreenActionVerifiedResult(target, actionLabel, callback)
        }
        fun clickViewById(viewId: String): Boolean = instance?.clickByViewId(viewId) ?: false
        fun clickViewByIdVerifiedResult(
            viewId: String,
            callback: (ActionVerificationResult) -> Unit
        ) {
            val service = instance
            if (service == null) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        false, null, false, ActionEvidenceSource.NONE,
                        "ACCESSIBILITY_SERVICE_UNAVAILABLE", UniversalInteractionAction.CLICK
                    )
                )
            } else service.clickViewByIdVerifiedResult(viewId, callback)
        }
        fun clickBoundsVerifiedResult(
            bounds: ScreenElementBounds,
            callback: (ActionVerificationResult) -> Unit
        ) {
            val service = instance
            if (service == null) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        false, null, false, ActionEvidenceSource.NONE,
                        "ACCESSIBILITY_SERVICE_UNAVAILABLE", UniversalInteractionAction.CLICK
                    )
                )
            } else service.clickBoundsVerifiedResult(bounds, callback)
        }
        fun longPressScreenElement(target: String): Boolean = instance?.longPressByLabel(target) ?: false
        fun dragScreenElements(source: String, destination: String): Boolean =
            instance?.dragBetweenLabels(source, destination) ?: false
        fun dismissKeyboard(): Boolean = instance?.dismissKeyboard() ?: false
        fun copyFocusedText(): Boolean = instance?.copyFocusedText() ?: false
        internal fun copyFocusedTextTransaction(): UniversalInteractionResult? =
            instance?.copyFocusedTextTransaction()
        fun copyChatGptCodeBlock(): Boolean =
            instance?.copyChatGptCodeBlockTransaction()?.isVerifiedSuccess ?: false
        internal fun copyChatGptCodeBlockTransaction(): UniversalInteractionResult? =
            instance?.copyChatGptCodeBlockTransaction()
        fun pasteIntoFocusedField(): Boolean =
            instance?.pasteIntoFocusedFieldTransaction()?.isVerifiedSuccess ?: false
        internal fun pasteIntoFocusedFieldTransaction(): UniversalInteractionResult? =
            instance?.pasteIntoFocusedFieldTransaction()
        fun selectAllInFocusedField(): Boolean = instance?.selectAllInFocusedField() ?: false
        internal fun selectAllInFocusedFieldTransaction(): UniversalInteractionResult? =
            instance?.selectAllInFocusedFieldTransaction()
        fun selectTextRange(startText: String, endText: String): Boolean =
            instance?.selectTextRangeInFocusedField(startText, endText) ?: false
        internal fun selectTextRangeTransaction(startText: String, endText: String): UniversalInteractionResult? =
            instance?.selectTextRangeInFocusedFieldTransaction(startText, endText)
        fun deletePreviousWord(): Boolean = instance?.deletePreviousWordInFocusedField() ?: false
        internal fun deletePreviousWordTransaction(): UniversalInteractionResult? =
            instance?.deletePreviousWordInFocusedFieldTransaction()
        fun deleteSelection(): Boolean = instance?.deleteSelectionInFocusedField() ?: false
        internal fun deleteSelectionTransaction(): UniversalInteractionResult? =
            instance?.deleteSelectionInFocusedFieldTransaction()
        fun deleteAllText(): Boolean = instance?.clearFocusedField() ?: false
        internal fun deleteAllTextTransaction(): UniversalInteractionResult? =
            instance?.clearFocusedFieldTransaction()
        fun insertNewLine(): Boolean = instance?.insertNewLineInFocusedField() ?: false
        internal fun insertNewLineTransaction(): UniversalInteractionResult? =
            instance?.insertNewLineInFocusedFieldTransaction()
        fun replaceText(oldText: String, newText: String): Boolean =
            instance?.replaceTextInFocusedField(oldText, newText) ?: false
        internal fun replaceTextTransaction(oldText: String, newText: String): UniversalInteractionResult? =
            instance?.replaceTextInFocusedFieldTransaction(oldText, newText)
        fun undoTextEdit(): Boolean = instance?.undoLastTextEdit() ?: false
        internal fun undoTextEditTransaction(): UniversalInteractionResult? =
            instance?.undoLastTextEditTransaction()
        fun typeText(value: String): Boolean = instance?.typeIntoFocusedField(value) ?: false
        internal fun typeTextTransaction(
            value: String,
            expectedPackage: String
        ): UniversalInteractionResult? =
            instance?.typeIntoFocusedFieldTransaction(value, expectedPackage)
        fun typeIntoMessageField(value: String, expectedPackage: String): Boolean =
            instance?.typeIntoMessageField(value, expectedPackage) ?: false
        internal fun typeIntoMessageFieldTransaction(
            value: String,
            expectedPackage: String
        ): UniversalInteractionResult? =
            instance?.typeIntoMessageFieldTransaction(value, expectedPackage)
        fun screenContainsText(expected: String): Boolean = instance?.screenContainsText(expected) ?: false
        fun visibleTextMatchCount(expected: String): Int? = instance?.visibleTextMatchCount(expected)
        fun appendText(value: String): Boolean = instance?.appendToFocusedField(value) ?: false
        internal fun appendTextTransaction(
            value: String,
            expectedTarget: InteractionTargetSnapshot? = null
        ): UniversalInteractionResult? =
            instance?.appendToFocusedFieldTransaction(value, expectedTarget)
        fun readFocusedFieldText(): String? = instance?.readFocusedFieldText()
        fun typeFocusedFieldVerified(value: String): Pair<Boolean, String?> =
            instance?.typeIntoFocusedFieldVerified(value) ?: (false to null)
        fun hasFocusedTextField(): Boolean = instance?.hasFocusedTextField() ?: false
        fun focusUniqueEditableField(): Boolean = instance?.textEditingController?.focusUniqueEditableField() ?: false
        fun currentModalState(): ModalState = instance?.currentModalState() ?: ModalState.NONE
        fun previousAppPackage(): String? = AppFocusMemory.previousPackage(currentPackage())
        fun isPackageForeground(packageName: String): Boolean = instance?.isPackageForeground(packageName) ?: false
        fun hasExternalWindow(): Boolean = instance?.hasExternalWindow() ?: false
        internal fun sendMessageResult(
            expectedPackage: String,
            expectedText: String
        ): ActionVerificationResult {
            val service = instance ?: return VoiceTaskActionVerifier.classify(
                actionAccepted = false,
                postconditionVerified = null,
                evidenceFresh = false,
                evidenceSource = ActionEvidenceSource.NONE,
                reasonCode = "ACCESSIBILITY_SERVICE_UNAVAILABLE",
                action = UniversalInteractionAction.SEND
            )
            return service.sendCurrentMessageResult(expectedPackage, expectedText)
        }
        fun sendMessage(expectedPackage: String, expectedText: String): Boolean =
            instance?.sendCurrentMessage(expectedPackage, expectedText) ?: false
        fun controlMedia(action: SahabCommand.MediaAction): Boolean = instance?.controlMedia(action) ?: false
        fun launchApp(packageName: String): Boolean = instance?.launchPackage(packageName) ?: false
        fun launchIntent(intent: android.content.Intent): Boolean = instance?.launchExternalIntent(intent) ?: false
        internal fun captureCurrentSemanticSnapshot(): ScreenSemanticSnapshot? =
            instance?.captureSemanticSnapshotForVision()

        internal fun captureCurrentScreenBitmap(callback: (Bitmap?) -> Unit): Boolean {
            val service = instance ?: return false
            service.captureBitmapForVision(callback)
            return true
        }

        fun currentPackage(): String? = instance?.activePackageName()
        fun currentWebUrl(): String? = instance?.activeWebUrl()
        fun currentScreenSignature(): String? =
            instance?.let { service ->
                service.currentApplicationRoot()?.let(ScreenContextMemory::liveSignature)
            }
        fun currentApplicationWindowId(): Int? =
            instance?.currentApplicationRoot()?.windowId
        fun isEnabled(): Boolean = instance != null
        fun currentInteractionGeneration(): Long =
            instance?.currentInteractionGeneration() ?: -1L
        internal fun focusedInteractionTargetSnapshot(): InteractionTargetSnapshot? =
            instance?.focusedInteractionTargetSnapshot()
        internal fun focusedInteractionTargetSnapshotForPackage(packageName: String): InteractionTargetSnapshot? =
            instance?.focusedInteractionTargetSnapshotForPackage(packageName)
    }
}
