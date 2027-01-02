package com.sahab.assistant

import android.os.Handler
import android.os.Looper
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Executes one explicitly parsed, user-approved Accessibility action.
 * This adapter composes SAHAB's verified Accessibility entry points; it never
 * interprets model-generated action payloads or retries ambiguous dispatches.
 */
internal class SahabDeviceAgent(private val appContext: android.content.Context? = null) : SahabAgent {
    // Created on first dispatch rather than at construction: declaring which task
    // kinds this agent owns must not require a live Android main looper.
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private data class AppLaunchAttempt(
        val app: InstalledSahabApp?,
        val ambiguousLabels: List<String> = emptyList(),
        val blocked: Boolean = false,
        val cancelledBeforeDispatch: Boolean = false
    )

    private data class DevicePreflight(
        val beforeGeneration: Long,
        val beforeWindowId: Int?,
        val snapshot: ScreenSemanticSnapshot?,
        val expectedPackage: String?,
        val modalBlocksAutomation: Boolean,
        val screenSignature: String?,
        val afterGeneration: Long,
        val afterWindowId: Int?
    )

    override val id: SahabAgentId = SahabAgentId.DEVICE

    override fun supports(kind: SahabAgentTaskKind): Boolean =
        kind == SahabAgentTaskKind.DEVICE_TASK

    override fun describe(task: SahabAgentTask): SahabAgentResult {
        val parsed = VoiceCommandParser.parseWithResult(task.objective)
        val installedAppName = explicitInstalledAppName(task.objective)
        if (!SahabDeviceAgentPolicy.isSupported(parsed) && installedAppName == null) {
            return SahabAgentResult(
                id, SahabAgentOutcome.UNSUPPORTED,
                "الأوامر المتاحة حالياً: الضغط على عنصر مسمى غير حساس، الضغط المطول عليه، السحب بين عنصرين مسميين، التمرير، والتنقل النظامي. لا تُقبل الأهداف المرقمة أو المرجعية أو العمليات الحساسة."
            )
        }
        if (!SahabAccessibilityService.isEnabled()) {
            return SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "فعّل خدمة إمكانية الوصول في سحاب قبل تنفيذ أمر الجهاز."
            )
        }
        val foregroundPackage = SahabAccessibilityService.currentPackage().orEmpty()
        if (installedAppName == null && !SahabDeviceAgentPolicy.targetMatches(task.target, foregroundPackage)) {
            return SahabAgentResult(
                id, SahabAgentOutcome.BLOCKED,
                "التطبيق الأمامي لا يطابق الحزمة المطلوبة؛ لم يتم تجهيز إجراء للتنفيذ."
            )
        }
        return SahabAgentResult(
            id, SahabAgentOutcome.COMPLETED,
            if (installedAppName != null) "طلب فتح التطبيق: $installedAppName. يتطلب موافقة صريحة، وسيتم التحقق من ظهوره في المقدمة دون إعادة محاولة." else "التطبيق: ${foregroundPackage.ifBlank { "غير محدد" }}. الأمر: ${SahabDeviceAgentPolicy.actionLabel(parsed.command)}. يتطلب موافقة صريحة، وسيُعاد التحقق من التطبيق والنافذة والجيل قبل الإرسال. لا توجد سلسلة أو إعادة محاولة تلقائية."
        )
    }

    override fun execute(
        task: SahabAgentTask,
        context: SahabAgentExecutionContext
    ): SahabAgentResult {
        context.ensureActive()
        if (!SahabAccessibilityService.isEnabled()) return needsService()

        val parsed = VoiceCommandParser.parseWithResult(task.objective)
        val installedAppName = explicitInstalledAppName(task.objective)
        if (!SahabDeviceAgentPolicy.isSupported(parsed) && installedAppName == null) {
            return SahabAgentResult(
                id, SahabAgentOutcome.UNSUPPORTED,
                "الأمر غير مدعوم في نطاق وكيل الجهاز الحالي؛ لم يُرسل أي إجراء."
            )
        }

        if (installedAppName != null) {
            return launchInstalledApp(installedAppName, context)
        }

        val preflight = runOnMain(context) {
            DevicePreflight(
                beforeGeneration = SahabAccessibilityService.currentInteractionGeneration(),
                beforeWindowId = SahabAccessibilityService.currentApplicationWindowId(),
                snapshot = SahabAccessibilityService.captureCurrentSemanticSnapshot(),
                expectedPackage = SahabAccessibilityService.currentPackage(),
                modalBlocksAutomation = SahabAccessibilityService.currentModalState().blocksAutomation,
                screenSignature = SahabAccessibilityService.currentScreenSignature(),
                afterGeneration = SahabAccessibilityService.currentInteractionGeneration(),
                afterWindowId = SahabAccessibilityService.currentApplicationWindowId()
            )
        } ?: return SahabAgentResult(
            id, SahabAgentOutcome.NEEDS_USER_INPUT,
            "تعذر التقاط سياق Accessibility على خيط Android الرئيسي ضمن المهلة."
        )
        val snapshot = preflight.snapshot ?: return SahabAgentResult(
            id, SahabAgentOutcome.NEEDS_USER_INPUT,
            "لا توجد نافذة تطبيق أمامية صالحة. افتح التطبيق المقصود ثم أعد الطلب."
        )
        val expectedPackage = task.target?.trim()?.takeIf { it.isNotBlank() }
        if (!SahabDeviceAgentPolicy.targetMatches(expectedPackage, snapshot.packageName)) {
            return SahabAgentResult(
                id, SahabAgentOutcome.BLOCKED,
                "الحزمة الأمامية لا تطابق الحزمة المطلوبة؛ لم أرسل الإجراء."
            )
        }
        if (preflight.modalBlocksAutomation) {
            return SahabAgentResult(
                id, SahabAgentOutcome.BLOCKED,
                "توجد نافذة أو حالة نظام تمنع الأتمتة حالياً؛ لم أرسل الإجراء."
            )
        }
        val screenSignature = preflight.screenSignature
        if (screenSignature.isNullOrBlank() ||
            !SahabDeviceAgentPolicy.sameContext(
                preflight.beforeGeneration,
                preflight.afterGeneration,
                snapshot.packageName,
                preflight.expectedPackage,
                preflight.beforeWindowId,
                preflight.afterWindowId
            )
        ) {
            return SahabAgentResult(
                id, SahabAgentOutcome.BLOCKED,
                "تغيرت هوية الشاشة أو النافذة أثناء تجهيز الأمر؛ لم أرسل الإجراء."
            )
        }

        val expectedWindowId = preflight.afterWindowId
            ?: return SahabAgentResult(id, SahabAgentOutcome.BLOCKED, "معرف نافذة التطبيق غير متاح؛ لم أرسل الإجراء.")
        context.ensureActive()
        val verification = dispatchAndAwait(
            command = parsed.command,
            expectedPackage = snapshot.packageName,
            expectedScreenSignature = screenSignature,
            expectedGeneration = preflight.afterGeneration,
            expectedWindowId = expectedWindowId,
            context = context
        ) ?: return SahabAgentResult(
            id, SahabAgentOutcome.NEEDS_USER_INPUT,
            "لم يصل تحقق نهائي ضمن المهلة. لا أستطيع تأكيد التنفيذ، ولم أكرر الإجراء."
        )

        val outcome = when (verification.outcome) {
            ActionOutcome.VERIFIED_SUCCESS -> SahabAgentOutcome.COMPLETED
            ActionOutcome.VERIFIED_FAILURE -> SahabAgentOutcome.FAILED
            ActionOutcome.AMBIGUOUS, ActionOutcome.NOT_APPLICABLE -> SahabAgentOutcome.NEEDS_USER_INPUT
        }
        val status = when (verification.outcome) {
            ActionOutcome.VERIFIED_SUCCESS -> "تم تنفيذ الإجراء والتحقق من شرطه اللاحق."
            ActionOutcome.VERIFIED_FAILURE -> "رفض محرك Accessibility الإجراء أو أثبت فشل شرطه اللاحق."
            ActionOutcome.AMBIGUOUS -> "أُرسل الإجراء أو قُبل إرساله، لكن الدليل اللاحق غير كافٍ؛ لن أكرره."
            ActionOutcome.NOT_APPLICABLE -> "لم يتوفر تحقق صالح لهذا الإجراء."
        }
        return SahabAgentResult(
            agentId = id,
            outcome = outcome,
            summary = buildString {
                append(status)
                append("\nالأمر: ").append(SahabDeviceAgentPolicy.actionLabel(parsed.command))
                append("\nالتطبيق: ").append(snapshot.packageName)
                append("\nمصدر التحقق: ").append(verification.evidenceSource)
                append("\nرمز التحقق: ").append(verification.reasonCode)
            },
            evidence = listOf(
                SahabAgentEvidence(
                    sourceId = "device-action-${context.taskId}",
                    observedAtMillis = System.currentTimeMillis(),
                    description = "نتيجة إجراء Accessibility من النوع ${verification.action ?: "UNKNOWN"}؛ ${verification.outcome}؛ ${verification.evidenceSource}. لا يتضمن الدليل نص الشاشة أو محتوى الحقول."
                )
            ),
            nextAction = if (verification.isVerifiedSuccess) {
                "يمكنك إصدار أمر مستقل للخطوة التالية؛ لا تُنفّذ سلسلة تلقائية."
            } else {
                "راجع الشاشة الحالية قبل إصدار أمر جديد. لا تعِد الإجراء ما دامت نتيجته غير مؤكدة."
            }
        )
    }


    /**
     * App launch is a dedicated allowlisted operation, not a generic screen tap.
     * Resolution must be unique and the foreground package must confirm the
     * postcondition. A missing/ambiguous result never falls back to a browser.
     */
    private fun launchInstalledApp(
        spokenName: String,
        context: SahabAgentExecutionContext
    ): SahabAgentResult {
        val appContext = appContext ?: return SahabAgentResult(
            id, SahabAgentOutcome.NEEDS_USER_INPUT,
            "سياق التطبيق غير متاح لفتح تطبيق مثبت؛ لم أرسل طلب تشغيل."
        )
        val attempt = runOnMain(context) {
            if (SahabAccessibilityService.currentModalState().blocksAutomation) {
                AppLaunchAttempt(null, blocked = true)
            } else {
                val matches = AppCatalog.findMatches(appContext, spokenName)
                when {
                    matches.size > 1 -> AppLaunchAttempt(
                        null, ambiguousLabels = matches.take(5).map { it.label }
                    )
                    matches.isEmpty() -> AppLaunchAttempt(null)
                    else -> if (context.markSideEffectDispatched()) {
                        AppLaunchAttempt(AppCatalog.launch(appContext, matches.single()))
                    } else {
                        AppLaunchAttempt(null, cancelledBeforeDispatch = true)
                    }
                }
            }
        } ?: return SahabAgentResult(
            id, SahabAgentOutcome.NEEDS_USER_INPUT,
            "تعذر تجهيز فتح التطبيق على خيط Android الرئيسي؛ لم أرسل طلب تشغيل."
        )
        if (attempt.cancelledBeforeDispatch) return SahabAgentResult(
            id, SahabAgentOutcome.BLOCKED,
            "أُلغي الطلب قبل إرسال تشغيل التطبيق؛ لم يتم إرسال أي إجراء."
        )
        if (attempt.blocked) return SahabAgentResult(
            id, SahabAgentOutcome.BLOCKED,
            "توجد نافذة أو حالة نظام تمنع تشغيل التطبيق بأمان؛ لم أرسل طلباً."
        )
        if (attempt.ambiguousLabels.isNotEmpty()) return SahabAgentResult(
            id, SahabAgentOutcome.NEEDS_USER_INPUT,
            "وجدت تطبيقات متشابهة: ${attempt.ambiguousLabels.joinToString("، ")}. اختر التطبيق المقصود من قائمة التطبيقات المثبتة."
        )
        val app = attempt.app ?: return SahabAgentResult(
            id, SahabAgentOutcome.NEEDS_USER_INPUT,
            "لم أجد تطبيقاً مثبتاً بهذا الاسم أو تعذر تشغيله. لم أفتح المتصفح."
        )

        val deadline = minOf(context.deadlineAtMillis, System.currentTimeMillis() + APP_LAUNCH_VERIFY_TIMEOUT_MS)
        while (System.currentTimeMillis() < deadline) {
            context.ensureActive()
            if (SahabAccessibilityService.isPackageForeground(app.packageName)) {
                return SahabAgentResult(
                    agentId = id,
                    outcome = SahabAgentOutcome.COMPLETED,
                    summary = "تم فتح ${app.label} والتحقق من ظهوره في المقدمة.\nالحزمة: ${app.packageName}\nمصدر التحقق: FOREGROUND_PACKAGE",
                    evidence = listOf(
                        SahabAgentEvidence(
                            sourceId = "app-launch-${context.taskId}",
                            observedAtMillis = System.currentTimeMillis(),
                            description = "Foreground package matched the uniquely resolved installed app; no screen text was captured."
                        )
                    )
                )
            }
            try {
                Thread.sleep(APP_LAUNCH_POLL_MS)
            } catch (_: InterruptedException) {
                // The app launch was already sent; keep the bounded foreground check alive.
            }
        }
        return SahabAgentResult(
            id, SahabAgentOutcome.NEEDS_USER_INPUT,
            "أرسلت طلب فتح ${app.label} لكن لم أتحقق من ظهوره في المقدمة. لم أكرر طلب التشغيل."
        )
    }

    private fun explicitInstalledAppName(raw: String): String? {
        val match = Regex("^(?:افتح|فتح|شغل|شغّل|open|launch)\\s+(?:تطبيق|التطبيق|برنامج|البرنامج|app|application)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(raw.trim()) ?: return null
        return match.groupValues[1].trim().takeIf { it.isNotBlank() && it.length <= 120 }
    }

    private fun dispatchAndAwait(
        command: SahabCommand,
        expectedPackage: String,
        expectedScreenSignature: String,
        expectedGeneration: Long,
        expectedWindowId: Int,
        context: SahabAgentExecutionContext
    ): ActionVerificationResult? {
        val latch = CountDownLatch(1)
        val result = AtomicReference<ActionVerificationResult?>()
        val delivered = java.util.concurrent.atomic.AtomicBoolean(false)
        val callback: (ActionVerificationResult) -> Unit = { value ->
            if (delivered.compareAndSet(false, true)) {
                result.set(value)
                latch.countDown()
            }
        }

        val dispatch = Runnable {
            try {
                context.ensureActive()
                val liveGeneration = SahabAccessibilityService.currentInteractionGeneration()
                val livePackage = SahabAccessibilityService.currentPackage()
                val liveWindowId = SahabAccessibilityService.currentApplicationWindowId()
                val liveSignature = SahabAccessibilityService.currentScreenSignature()
                val sameLease = SahabDeviceAgentPolicy.sameContext(
                    expectedGeneration,
                    liveGeneration,
                    expectedPackage,
                    livePackage,
                    expectedWindowId,
                    liveWindowId
                ) && liveSignature == expectedScreenSignature
                if (!sameLease) {
                    callback(
                        VoiceTaskActionVerifier.classify(
                            actionAccepted = false,
                            postconditionVerified = null,
                            evidenceFresh = false,
                            evidenceSource = ActionEvidenceSource.NONE,
                            reasonCode = "DEVICE_AGENT_CONTEXT_CHANGED_BEFORE_DISPATCH",
                            action = SahabDeviceAgentPolicy.actionKind(command)
                        )
                    )
                } else if (!context.markSideEffectDispatched()) {
                    callback(
                        VoiceTaskActionVerifier.classify(
                            actionAccepted = false,
                            postconditionVerified = null,
                            evidenceFresh = false,
                            evidenceSource = ActionEvidenceSource.NONE,
                            reasonCode = "DEVICE_AGENT_CANCELLED_BEFORE_DISPATCH",
                            action = SahabDeviceAgentPolicy.actionKind(command)
                        )
                    )
                } else {
                    when (command) {
                        is SahabCommand.Tap -> SahabAccessibilityService.clickScreenElementVerifiedResult(
                            target = command.target,
                            expectedPackage = expectedPackage,
                            expectedScreenSignature = expectedScreenSignature,
                            callback = callback
                        )
                        is SahabCommand.LongPress ->
                            SahabAccessibilityService.longPressScreenElementVerifiedResult(command.target, callback)
                        is SahabCommand.Drag ->
                            SahabAccessibilityService.dragScreenElementsVerifiedResult(
                                command.source, command.destination, callback
                            )
                        is SahabCommand.Scroll ->
                            SahabAccessibilityService.scrollCurrentScreenVerifiedResult(
                                command.direction, command.steps, command.fraction, callback
                            )
                        is SahabCommand.Navigate ->
                            SahabAccessibilityService.navigateVerifiedResult(command.action, callback)
                        else -> callback(
                            VoiceTaskActionVerifier.classify(
                                false, null, false, ActionEvidenceSource.NONE,
                                "DEVICE_AGENT_COMMAND_NOT_ALLOWLISTED",
                                SahabDeviceAgentPolicy.actionKind(command)
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                val dispatched = context.hasSideEffectBeenDispatched()
                callback(
                    VoiceTaskActionVerifier.classify(
                        actionAccepted = dispatched,
                        postconditionVerified = null,
                        evidenceFresh = false,
                        evidenceSource = ActionEvidenceSource.NONE,
                        reasonCode = if (dispatched) {
                            "DEVICE_AGENT_DISPATCH_EXCEPTION_OUTCOME_UNKNOWN"
                        } else {
                            "DEVICE_AGENT_DISPATCH_EXCEPTION_BEFORE_ACTION"
                        },
                        action = SahabDeviceAgentPolicy.actionKind(command)
                    )
                )
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return VoiceTaskActionVerifier.classify(
                actionAccepted = false, postconditionVerified = null, evidenceFresh = false,
                evidenceSource = ActionEvidenceSource.NONE,
                reasonCode = "DEVICE_AGENT_MUST_NOT_BLOCK_MAIN_THREAD",
                action = SahabDeviceAgentPolicy.actionKind(command)
            )
        }
        if (!mainHandler.post(dispatch)) {
            return VoiceTaskActionVerifier.classify(
                actionAccepted = false, postconditionVerified = null, evidenceFresh = false,
                evidenceSource = ActionEvidenceSource.NONE,
                reasonCode = "DEVICE_AGENT_MAIN_THREAD_DISPATCH_REJECTED",
                action = SahabDeviceAgentPolicy.actionKind(command)
            )
        }

        val deadline = System.currentTimeMillis() + ACTION_TIMEOUT_MS
        var interrupted = false
        try {
            while (System.currentTimeMillis() < deadline) {
                context.ensureActive()
                try {
                    if (latch.await(POLL_INTERVAL_MS, TimeUnit.MILLISECONDS)) return result.get()
                } catch (_: InterruptedException) {
                    // Dispatch already crossed its atomic boundary. Keep waiting
                    // for the bounded callback instead of abandoning its receipt.
                    interrupted = true
                }
            }
            return result.get()
        } finally {
            if (interrupted) Thread.currentThread().interrupt()
        }
    }

    private fun <T> runOnMain(
        context: SahabAgentExecutionContext,
        block: () -> T
    ): T? {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return runCatching {
                context.ensureActive()
                block()
            }.getOrNull()
        }
        val latch = CountDownLatch(1)
        val result = AtomicReference<Result<T>?>()
        if (!mainHandler.post {
                result.set(runCatching {
                    context.ensureActive()
                    block()
                })
                latch.countDown()
            }
        ) return null
        val deadline = System.currentTimeMillis() + PREFLIGHT_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            context.ensureActive()
            try {
                if (latch.await(POLL_INTERVAL_MS, TimeUnit.MILLISECONDS)) {
                    return result.get()?.getOrNull()
                }
            } catch (interrupted: InterruptedException) {
                if (!context.hasSideEffectBeenDispatched()) throw interrupted
                // A main-thread launch may already have happened; collect its result.
            }
        }
        context.ensureActive()
        return null
    }

    private fun needsService() = SahabAgentResult(
        id, SahabAgentOutcome.NEEDS_USER_INPUT,
        "خدمة إمكانية الوصول غير متاحة. فعّلها ثم أعد الأمر."
    )

    companion object {
        private const val PREFLIGHT_TIMEOUT_MS = 3_000L
        private const val ACTION_TIMEOUT_MS = 12_000L
        private const val APP_LAUNCH_VERIFY_TIMEOUT_MS = 5_000L
        private const val APP_LAUNCH_POLL_MS = 100L
        private const val POLL_INTERVAL_MS = 100L
    }
}

/** Pure preflight guards; these do not dispatch or authorize Android actions. */
internal object SahabDeviceAgentPolicy {
    fun isSupported(parsed: ParseResult): Boolean =
        parsed.source == ParseResult.Source.RULE &&
            parsed.confidence >= 0.75f &&
            when (val command = parsed.command) {
                is SahabCommand.Tap -> isSafeNamedTarget(command.target)
                is SahabCommand.LongPress -> isSafeNamedTarget(command.target)
                is SahabCommand.Drag ->
                    isSafeNamedTarget(command.source) && isSafeNamedTarget(command.destination)
                is SahabCommand.Scroll, is SahabCommand.Navigate -> true
                else -> false
            }

    private fun isSafeNamedTarget(value: String): Boolean {
        val normalized = ArabicTextNormalizer.forMatching(value).take(120)
        if (normalized.isBlank()) return false
        val sensitive = listOf(
            "ارسال", "ابعث", "send", "submit", "delete", "remove", "حذف", "مسح", "الغاء الحساب",
            "شراء", "اشتري", "دفع", "ادفع", "payment", "pay", "buy", "purchase", "checkout",
            "تحويل", "transfer", "bank", "بطاقة", "card", "call", "اتصال", "اتصل",
            "permission", "اذن", "صلاحية", "allow", "accept", "grant", "confirm", "تأكيد", "موافق", "موافقة",
            "password", "كلمة المرور", "otp", "verification", "تسجيل الخروج", "logout",
            "uninstall", "install", "subscribe", "unsubscribe", "اشتراك", "اشترك",
            "share", "publish", "post", "الغاء الاشتراك", "reset", "factory reset",
            "اعادة ضبط", "اعادة تعيين", "clear data", "مسح البيانات", "حذف الرسائل", "متابعة",
            // Discarding a file is destructive even though the Arabic word for
            // the trash folder does not contain a literal "حذف" substring.
            "سلة المحذوفات", "المهملات", "trash", "recycle"
        )
        return sensitive.none(normalized::contains)
    }

    fun targetMatches(expectedPackage: String?, actualPackage: String): Boolean =
        actualPackage.isNotBlank() &&
            (expectedPackage.isNullOrBlank() || expectedPackage == actualPackage)

    fun sameContext(
        beforeGeneration: Long,
        afterGeneration: Long,
        beforePackage: String,
        afterPackage: String?,
        beforeWindow: Int?,
        afterWindow: Int?
    ): Boolean =
        beforeGeneration >= 0L &&
            afterGeneration >= 0L &&
            beforeGeneration == afterGeneration &&
            beforePackage.isNotBlank() &&
            beforePackage == afterPackage &&
            beforeWindow != null &&
            beforeWindow >= 0 &&
            beforeWindow == afterWindow

    fun actionLabel(command: SahabCommand): String = when (command) {
        is SahabCommand.Tap -> "ضغط على: ${command.target.take(120)}"
        SahabCommand.TapReference -> "ضغط على العنصر المشار إليه"
        is SahabCommand.TapOrdinal -> "ضغط على عنصر مرقم"
        is SahabCommand.LongPress -> "ضغط مطول على: ${command.target.take(120)}"
        is SahabCommand.Drag -> "سحب ${command.source.take(80)} إلى ${command.destination.take(80)}"
        is SahabCommand.Scroll -> "تمرير ${command.direction} — ${command.steps} خطوة"
        is SahabCommand.Navigate -> "تنقل نظامي ${command.action}"
        else -> "أمر غير مدعوم"
    }

    fun actionKind(command: SahabCommand): UniversalInteractionAction = when (command) {
        is SahabCommand.Tap, SahabCommand.TapReference, is SahabCommand.TapOrdinal ->
            UniversalInteractionAction.CLICK
        is SahabCommand.LongPress -> UniversalInteractionAction.LONG_PRESS
        is SahabCommand.Drag -> UniversalInteractionAction.DRAG
        is SahabCommand.Scroll -> UniversalInteractionAction.SCROLL
        is SahabCommand.Navigate -> UniversalInteractionAction.NAVIGATE
        else -> UniversalInteractionAction.CUSTOM_ACTION
    }
}
