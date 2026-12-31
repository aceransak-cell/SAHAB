package com.sahab.assistant

import org.junit.Assert.*
import org.junit.Test

class SahabVisionAgentTest {
    @Test fun liveScreenRequestsRouteToVisionSpecialist() {
        assertEquals(
            SahabAgentTaskKind.SCREEN_UNDERSTANDING,
            SahabAgentOrchestrator.classify("حلل الشاشة الحالية")
        )
        assertEquals(
        )
    }

    @Test fun externalImageRequestsRemainDistinctFromLiveScreenRequests() {
        assertEquals(
            SahabAgentTaskKind.IMAGE_UNDERSTANDING,
            SahabAgentOrchestrator.classify("حلل الصورة")
        )
        assertEquals(
            SahabAgentTaskKind.SCREEN_UNDERSTANDING,
            SahabAgentOrchestrator.classify("اقرأ الشاشة الحالية")
        )
    }

    @Test fun optionalPackageTargetMustMatchForegroundPackage() {
        assertTrue(SahabVisionAgentPolicy.targetMatches(null, "com.example.app"))
        assertTrue(SahabVisionAgentPolicy.targetMatches("", "com.example.app"))
        assertTrue(SahabVisionAgentPolicy.targetMatches("com.example.app", "com.example.app"))
        assertFalse(SahabVisionAgentPolicy.targetMatches("com.other.app", "com.example.app"))
        assertFalse(SahabVisionAgentPolicy.targetMatches("com.example.app", ""))
    }

    @Test fun screenGenerationMustRemainStableAcrossCapture() {
        assertTrue(SahabVisionAgentPolicy.sameGeneration(12L, 12L))
        assertFalse(SahabVisionAgentPolicy.sameGeneration(12L, 13L))
        assertFalse(SahabVisionAgentPolicy.sameGeneration(-1L, -1L))
        assertFalse(SahabVisionAgentPolicy.sameGeneration(12L, -1L))
    }

    @Test fun imageUnderstandingRouteRequiresFreshContext() {
        val route = SahabAgentOrchestrator.route(
            SahabAgentTask(SahabAgentTaskKind.SCREEN_UNDERSTANDING, "حلل الشاشة")
        )
        assertNotNull(route)
        assertTrue(route!!.requiresFreshContext)
        assertFalse(route.requiresUserApproval)
    }
}
