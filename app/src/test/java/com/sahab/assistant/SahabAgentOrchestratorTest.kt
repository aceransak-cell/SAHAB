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

    @Test fun modelResultNeverAuthorizesAndroidAction() {
        val result = SahabAgentResult(SahabAgentId.DEVICE, SahabAgentOutcome.COMPLETED, "done")
        assertFalse(SahabAgentSafetyBoundary.mayExecuteAndroidAction(result))
    }
}
