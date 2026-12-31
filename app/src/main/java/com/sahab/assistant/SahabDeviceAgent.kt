package com.sahab.assistant

import android.content.Context
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Executes one explicitly parsed, user-approved Accessibility action.
 * This adapter composes SAHAB's verified Accessibility entry points; it never
 * interprets model-generated action payloads or retries ambiguous dispatches.
 */
internal class SahabDeviceAgent(context: Context) : SahabAgent {
    override val id: SahabAgentId = SahabAgentId.DEVICE

    override fun supports(kind: SahabAgentTaskKind): Boolean =
        kind == SahabAgentTaskKind.DEVICE_TASK

    override fun describe(task: SahabAgentTask): SahabAgentResult {
        val parsed = VoiceCommandParser.parseWithResult(task.objective)
        if (!SahabDeviceAgentPolicy.isSupported(parsed)) {
            return SahabAgentResult(
                id, SahabAgentOutcome.UNSUPPORTED,
                "الأوامر المتاحة حالياً: الضغط على عنصر محدد أو مرجعي أو مرقم، الضغط المطول، السحب، التمرير، والتنقل النظامي. لم يُرسل أي إجراء."
            )
        }
        if (!SahabAccessibilityService.isEnabled()) {
            return SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "فعّل خدمة إمكانية الوصول في سحاب قبل تنفيذ أمر الجهاز."
            )
        }
        return SahabAgentResult(
            id, SahabAgentOutcome.COMPLETED,
            "أمر جهاز واحد: ${SahabDeviceAgentPolicy.actionLabel(parsed.command)}. يتطلب موافقة صريحة، وسيُعاد التحقق من التطبيق والنافذة والجيل قبل الإرسال. لا توجد سلسلة أو إعادة محاولة تلقائية."
        )
    }

    override fun execute(
        task: SahabAgentTask,
        context: SahabAgentExecutionContext
    ): SahabAgentResult {
        context.ensureActive()
        if (!SahabAccessibilityService.isEnabled()) return needsService()

        val parsed = VoiceCommandParser.parseWithResult(task.objective)
        if (!SahabDeviceAgentPolicy.isSupported(parsed)) {
            return SahabAgentResult(
                id, SahabAgentOutcome.UNSUPPORTED,
                "الأمر غير مدعوم في نطاق وكيل الجهاز الحالي؛ لم يُرسل أي إجراء."
            )
        }

        val beforeGeneration = SahabAccessibilityService.currentInteractionGeneration()
        val snapshot = SahabAccessibilityService.captureCurrentSemanticSnapshot()
            ?: return SahabAgentResult(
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
        if (SahabAccessibilityService.currentModalState().blocksAutomation) {
            return SahabAgentResult(
                id, SahabAgentOutcome.BLOCKED,
                "توجد نافذة أو حالة نظام تمنع الأتمتة حالياً؛ لم أرسل الإجراء."
            )
        }
        val screenSignature = SahabAccessibilityService.currentScreenSignature()
        val windowId = SahabAccessibilityService.currentApplicationWindowId()
        val afterSnapshotGeneration = SahabAccessibilityService.currentInteractionGeneration()
        if (screenSignature.isNullOrBlank() || windowId == null ||
            !SahabDeviceAgentPolicy.sameContext(
                beforeGeneration,
                afterSnapshotGeneration,
                snapshot.packageName,
                SahabAccessibilityService.currentPackage(),
                snapshot.windows.firstOrNull()?.id,
                windowId
            )
        ) {
            return SahabAgentResult(
                id, SahabAgentOutcome.BLOCKED,
                "تغيرت هوية الشاشة أو النافذة أثناء تجهيز الأمر؛ لم أرسل الإجراء."
            )
        }

        context.ensureActive()
        val verification = dispatchAndAwait(
            command = parsed.command,
            expectedPackage = snapshot.packageName,
            expectedScreenSignature = screenSignature,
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

    private fun dispatchAndAwait(
        command: SahabCommand,
        expectedPackage: String,
        expectedScreenSignature: String,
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

        try {
            when (command) {
                is SahabCommand.Tap -> SahabAccessibilityService.clickScreenElementVerifiedResult(
                    target = command.target,
                    expectedPackage = expectedPackage,
                    expectedScreenSignature = expectedScreenSignature,
                    callback = callback
                )
                SahabCommand.TapReference ->
                    SahabAccessibilityService.clickLastVerifiedTargetResult(callback)
                is SahabCommand.TapOrdinal ->
                    SahabAccessibilityService.clickScreenOrdinalVerifiedResult(command.index, callback)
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
                else -> return null
            }
        } catch (_: Exception) {
            return VoiceTaskActionVerifier.classify(
                actionAccepted = false,
                postconditionVerified = null,
                evidenceFresh = false,
                evidenceSource = ActionEvidenceSource.NONE,
                reasonCode = "DEVICE_AGENT_DISPATCH_EXCEPTION",
                action = SahabDeviceAgentPolicy.actionKind(command)
            )
        }

        val deadline = System.currentTimeMillis() + ACTION_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            context.ensureActive()
            if (latch.await(POLL_INTERVAL_MS, TimeUnit.MILLISECONDS)) return result.get()
        }
        context.ensureActive()
        return result.get()
    }

    private fun needsService() = SahabAgentResult(
        id, SahabAgentOutcome.NEEDS_USER_INPUT,
        "خدمة إمكانية الوصول غير متاحة. فعّلها ثم أعد الأمر."
    )

    companion object {
        private const val ACTION_TIMEOUT_MS = 12_000L
        private const val POLL_INTERVAL_MS = 100L
    }
}

/** Pure preflight guards; these do not dispatch or authorize Android actions. */
internal object SahabDeviceAgentPolicy {
    fun isSupported(parsed: ParseResult): Boolean =
        parsed.source == ParseResult.Source.RULE &&
            parsed.confidence >= 0.75f &&
            when (parsed.command) {
                is SahabCommand.Tap,
                SahabCommand.TapReference,
                is SahabCommand.TapOrdinal,
                is SahabCommand.LongPress,
                is SahabCommand.Drag,
                is SahabCommand.Scroll,
                is SahabCommand.Navigate -> true
                else -> false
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
        is SahabCommand.Tap -> "ضغط على عنصر مسمى"
        SahabCommand.TapReference -> "ضغط على العنصر المشار إليه"
        is SahabCommand.TapOrdinal -> "ضغط على عنصر مرقم"
        is SahabCommand.LongPress -> "ضغط مطول"
        is SahabCommand.Drag -> "سحب عنصر"
        is SahabCommand.Scroll -> "تمرير الشاشة"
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
