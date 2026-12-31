package com.sahab.assistant

import java.util.UUID
import java.util.concurrent.ExecutorService

/**
 * Explicit two-stage workflow: research first, then prepare a source-grounded
 * content draft from the exact typed evidence returned by research.
 * Approval is deliberately requested by the caller between the two stages.
 */
internal class SahabAgentWorkflowEngine(
    private val coordinator: SahabAgentCoordinator
) {
    data class ResearchStage(
        val workflowId: String,
        val researchReceipt: SahabAgentRuntimeCore.ExecutionReceipt,
        val draftPlan: SahabAgentCoordinator.Plan?
    )

    data class WorkflowReceipt(
        val workflowId: String,
        val research: SahabAgentRuntimeCore.ExecutionReceipt,
        val draft: SahabAgentRuntimeCore.ExecutionReceipt?
    )

    fun researchAndPrepareDraft(
        topic: String,
        feedUrl: String? = null,
        executor: ExecutorService
    ): ResearchStage {
        val workflowId = UUID.randomUUID().toString()
        val researchPlan = when (val planned = coordinator.plan(
            request = "ابحث عن: " + topic.trim().take(MAX_TOPIC_CHARS),
            target = feedUrl
        )) {
            is SahabAgentCoordinator.PlanningResult.Ready -> planned.plan
            is SahabAgentCoordinator.PlanningResult.Rejected ->
                return ResearchStage(workflowId, rejectedReceipt(workflowId, planned.reason), null)
        }
        if (researchPlan.specialist != SahabAgentId.RESEARCH) {
            return ResearchStage(workflowId, rejectedReceipt(workflowId, "WORKFLOW_RESEARCH_ROUTE_REQUIRED"), null)
        }
        val research = coordinator.execute(researchPlan, executor)
        if (research.state != SahabAgentTaskState.SUCCEEDED ||
            research.result?.evidence.isNullOrEmpty()
        ) return ResearchStage(workflowId, research, null)

        val contentPlan = when (val planned = coordinator.plan(
            request = "أنشئ محتوى موثقاً عن: " + topic.trim().take(MAX_TOPIC_CHARS),
            nowMillis = System.currentTimeMillis(),
            upstreamEvidence = research.result!!.evidence
        )) {
            is SahabAgentCoordinator.PlanningResult.Ready -> planned.plan
            is SahabAgentCoordinator.PlanningResult.Rejected -> null
        }
        return ResearchStage(workflowId, research, contentPlan)
    }

    /** Prepares an approval-gated handoff of research evidence into a selected local notebook. */
    fun prepareKnowledgeHandoff(
        stage: ResearchStage,
        notebookId: String
    ): SahabAgentCoordinator.PlanningResult {
        val evidence = stage.researchReceipt.result?.evidence.orEmpty()
        if (evidence.isEmpty()) {
            return SahabAgentCoordinator.PlanningResult.Rejected("لا توجد أدلة بحث صالحة لحفظها.")
        }
        if (notebookId.isBlank()) {
            return SahabAgentCoordinator.PlanningResult.Rejected("حدد دفتر المعرفة المستهدف.")
        }
        return coordinator.plan(
            request = "احفظ في دفتر المعرفة أدلة البحث المرتبطة بالمصادر",
            target = notebookId,
            upstreamEvidence = evidence
        )
    }

    /** Must be called only after the user explicitly approves the draft-generation stage. */
    fun executeApprovedDraft(
        stage: ResearchStage,
        executor: ExecutorService,
        approvalGranted: Boolean
    ): WorkflowReceipt {
        val plan = stage.draftPlan
        if (plan == null) return WorkflowReceipt(stage.workflowId, stage.researchReceipt, null)
        val draft = coordinator.execute(
            plan = plan,
            executor = executor,
            approvalGranted = approvalGranted
        )
        return WorkflowReceipt(stage.workflowId, stage.researchReceipt, draft)
    }

    private fun rejectedReceipt(workflowId: String, reason: String) =
        SahabAgentRuntimeCore.ExecutionReceipt(
            taskId = workflowId,
            correlationId = workflowId,
            agentId = SahabAgentId.RESEARCH,
            state = SahabAgentTaskState.REJECTED,
            errorCode = reason.take(300),
            startedAtMillis = System.currentTimeMillis(),
            finishedAtMillis = System.currentTimeMillis()
        )

    companion object { private const val MAX_TOPIC_CHARS = 500 }
}
