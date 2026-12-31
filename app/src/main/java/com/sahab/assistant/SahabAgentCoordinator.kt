package com.sahab.assistant

import android.content.Context
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Application-facing coordinator joining natural-language classification,
 * deterministic routing, the executable registry and the runtime core.
 *
 * It intentionally keeps request text in memory only. Durable scheduling must
 * use an encrypted payload store before any task text is persisted.
 */
internal class SahabAgentCoordinator(context: Context) {
    data class Plan(
        val envelope: SahabAgentTaskEnvelope,
        val prepared: SahabAgentRuntimeCore.PreparedTask,
        val description: SahabAgentResult
    ) {
        val requiresApproval: Boolean get() = prepared.requiresUserApproval
        val specialist: SahabAgentId get() = prepared.agentId
    }

    sealed class PlanningResult {
        data class Ready(val plan: Plan) : PlanningResult()
        data class Rejected(val reason: String) : PlanningResult()
    }

    private val runtime = SahabAgentRuntimeFactory.create(context.applicationContext)
    private val inFlight = ConcurrentHashMap<String, AtomicBoolean>()

    fun plan(
        request: String,
        target: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
        upstreamEvidence: List<SahabAgentEvidence> = emptyList()
    ): PlanningResult {
        val cleanRequest = request.trim().take(MAX_REQUEST_CHARS)
        if (cleanRequest.isBlank()) return PlanningResult.Rejected("أدخل وصف المهمة أولاً.")
        val kind = classify(cleanRequest)
        if (kind == SahabAgentTaskKind.WEB_RESEARCH &&
            SahabBrain.interpret(cleanRequest).requiresClarification
        ) {
            return PlanningResult.Rejected("حدد موضوع البحث أو المصادر المطلوبة قبل تشغيل وكيل البحث.")
        }
        if (kind == SahabAgentTaskKind.UNKNOWN) {
            return PlanningResult.Rejected(
                "لم أتعرف على نوع المهمة. وضح هل تريد البحث أو إنتاج محتوى أو استرجاع المعرفة."
            )
        }
        val cleanTarget = target?.trim()?.takeIf { it.isNotBlank() }?.take(MAX_TARGET_CHARS)
        val safeEvidence = upstreamEvidence.asSequence()
            .filter { it.sourceUri?.startsWith("https://", ignoreCase = true) == true }
            .take(30)
            .map { it.copy(description = it.description.take(1_200)) }
            .toList()
        val task = SahabAgentTask(kind, cleanRequest, cleanTarget, nowMillis, safeEvidence)
        val envelope = SahabAgentTaskEnvelope(
            task = task,
            taskId = UUID.randomUUID().toString(),
            correlationId = UUID.randomUUID().toString(),
            idempotencyKey = UUID.randomUUID().toString(),
            createdAtMillis = nowMillis,
            expiresAtMillis = nowMillis + TASK_TTL_MS,
            source = "agent_dashboard"
        )
        return when (val preparation = runtime.prepare(envelope, nowMillis)) {
            is SahabAgentRuntimeCore.Preparation.Rejected ->
                PlanningResult.Rejected("رفض المنسق المهمة: " + preparation.issues.joinToString())
            is SahabAgentRuntimeCore.Preparation.Ready -> {
                val prepared = preparation.prepared
                val description = runtime.describe(prepared)
                    ?: return PlanningResult.Rejected("تعذر الحصول على وصف صالح من الوكيل المختص.")
                if (description.outcome == SahabAgentOutcome.UNSUPPORTED) {
                    return PlanningResult.Rejected("الوكيل المختص لم يربط بمنفذ تنفيذ بعد.")
                }
                PlanningResult.Ready(Plan(envelope, prepared, description))
            }
        }
    }

    fun execute(
        plan: Plan,
        executor: ExecutorService,
        approvalGranted: Boolean = false,
        freshContextVerified: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): SahabAgentRuntimeCore.ExecutionReceipt {
        val gate = AtomicBoolean(false)
        val existing = inFlight.putIfAbsent(plan.envelope.taskId, gate)
        if (existing != null || !gate.compareAndSet(false, true)) {
            return SahabAgentRuntimeCore.ExecutionReceipt(
                plan.envelope.taskId,
                plan.envelope.correlationId,
                plan.specialist,
                SahabAgentTaskState.REJECTED,
                errorCode = "DUPLICATE_IN_FLIGHT_EXECUTION",
                startedAtMillis = nowMillis,
                finishedAtMillis = nowMillis
            )
        }
        return try {
            runtime.execute(
                prepared = plan.prepared,
                executor = executor,
                nowMillis = nowMillis,
                timeoutMillis = EXECUTION_TIMEOUT_MS,
                approvalGranted = approvalGranted,
                freshContextVerified = freshContextVerified
            )
        } finally {
            inFlight.remove(plan.envelope.taskId, gate)
        }
    }

    private fun classify(request: String): SahabAgentTaskKind {
        val routed = SahabAgentOrchestrator.classify(request)
        if (routed != SahabAgentTaskKind.UNKNOWN) return routed
        return when (SahabBrain.interpret(request).domain) {
            SahabIntentDomain.WEB_SEARCH, SahabIntentDomain.ACADEMIC_QUERY ->
                SahabAgentTaskKind.WEB_RESEARCH
            SahabIntentDomain.CAMERA_OR_OCR, SahabIntentDomain.SCREEN_REFERENCE ->
                SahabAgentTaskKind.IMAGE_UNDERSTANDING
            SahabIntentDomain.CHAT_ASSISTANT -> SahabAgentTaskKind.UNKNOWN
            else -> SahabAgentTaskKind.UNKNOWN
        }
    }

    companion object {
        private const val MAX_REQUEST_CHARS = 2_000
        private const val MAX_TARGET_CHARS = 2_000
        private const val TASK_TTL_MS = 120_000L
        private const val EXECUTION_TIMEOUT_MS = 90_000L
    }
}
