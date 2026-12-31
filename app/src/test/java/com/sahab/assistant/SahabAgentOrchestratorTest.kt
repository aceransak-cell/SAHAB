package com.sahab.assistant

import org.junit.Assert.*
import org.junit.Test

class SahabAgentOrchestratorTest {
    @Test fun routesResearchToResearchAgent() {
        val route = SahabAgentOrchestrator.route(
            SahabAgentTask(SahabAgentTaskKind.WEB_RESEARCH, "ابحث عن الموضوع")
        )
        assertNotNull(route)
        assertEquals(SahabAgentId.RESEARCH, route?.specialist)
        assertFalse(route?.requiresFreshContext ?: true)
    }

    @Test fun deviceTasksRequireFreshContextAndApproval() {
        val route = SahabAgentOrchestrator.route(
            SahabAgentTask(SahabAgentTaskKind.DEVICE_TASK, "افتح الإعدادات")
        )
        assertEquals(SahabAgentId.DEVICE, route?.specialist)
        assertTrue(route?.requiresFreshContext ?: false)
        assertTrue(route?.requiresUserApproval ?: false)
    }

    @Test fun commonDeviceGestureRequestsRouteToDeviceSpecialist() {
        listOf(
            "اضغط على الإعدادات",
            "انقر على زر المزيد",
            "مرر الشاشة للأسفل",
            "اسحب العنصر إلى المجلد",
            "اضغط مطولاً على العنصر",
            "ارجع للخلف",
            "Go back"
        ).forEach { request ->
            assertEquals(
                request,
                SahabAgentTaskKind.DEVICE_TASK,
                SahabAgentOrchestrator.classify(request)
            )
        }
    }


    @Test fun explicitInstalledAppLaunchPhrasesRouteToDeviceSpecialist() {
        listOf(
            "افتح تطبيق واتساب",
            "شغل التطبيق تيليجرام",
            "Open app Spotify",
            "Launch application Signal"
        ).forEach { request ->
            assertEquals(
                request,
                SahabAgentTaskKind.DEVICE_TASK,
                SahabAgentOrchestrator.classify(request)
            )
        }
    }

    @Test fun unknownTaskDoesNotReceiveAgent() {
        assertNull(SahabAgentOrchestrator.route(
            SahabAgentTask(SahabAgentTaskKind.UNKNOWN, "...")
        ))
    }

    @Test fun spokenResearchPhrasesRouteToResearchSpecialist() {
        listOf("ابحث عن أحدث تطورات الذكاء الاصطناعي", "أريد مصادر عن بطاريات الحالة الصلبة")
            .forEach { request ->
                assertEquals(SahabAgentTaskKind.WEB_RESEARCH, SahabAgentOrchestrator.classify(request))
            }
    }

    @Test fun englishResearchRequestsRouteToResearchSpecialist() {
        assertEquals(
            SahabAgentTaskKind.WEB_RESEARCH,
            SahabAgentOrchestrator.classify("Search for recent solid state battery research")
        )
    }

    @Test fun spokenContentRequestsRouteToContentSpecialist() {
        assertEquals(
            SahabAgentTaskKind.CONTENT_PRODUCTION,
            SahabAgentOrchestrator.classify("أنشئ محتوى فيديو عن الطاقة الشمسية")
        )
    }

    @Test fun workflowDraftPhraseRoutesToContentAgent() {
        assertEquals(
            SahabAgentTaskKind.CONTENT_PRODUCTION,
            SahabAgentOrchestrator.classify("أنشئ محتوى موثقاً عن: بطاريات الحالة الصلبة")
        )
    }

    @Test fun researchEvidenceIngestionIntoKnowledgeRequiresApproval() {
        val task = SahabAgentTask(
            SahabAgentTaskKind.KNOWLEDGE_RETRIEVAL,
            "احفظ في دفتر المعرفة أدلة البحث",
            target = "notebook-id",
            upstreamEvidence = listOf(
                SahabAgentEvidence("source-1", "https://news.example/a", 100L, "Source")
            )
        )
        assertTrue(SahabAgentOrchestrator.route(task)?.requiresUserApproval ?: false)
    }

    @Test fun ordinaryLocalKnowledgeRetrievalDoesNotRequireWriteApproval() {
        val task = SahabAgentTask(
            SahabAgentTaskKind.KNOWLEDGE_RETRIEVAL,
            "ابحث في دفتر المعرفة",
            target = "notebook-id"
        )
        assertFalse(SahabAgentOrchestrator.route(task)?.requiresUserApproval ?: true)
    }

    @Test fun modelResultNeverAuthorizesAndroidAction() {
        val result = SahabAgentResult(SahabAgentId.DEVICE, SahabAgentOutcome.COMPLETED, "done")
        assertFalse(SahabAgentSafetyBoundary.mayExecuteAndroidAction(result))
    }
}
