package com.sahab.assistant

import org.junit.Assert.*
import org.junit.Test

class ContentProductionPlannerTest {
    @Test fun emptyTitleDoesNotCreatePlan() {
        assertNull(ContentProductionPlanner.create("  "))
    }

    @Test fun planKeepsReviewAndPublishingGates() {
        val plan = ContentProductionPlanner.create("موضوع الفيديو")
        assertNotNull(plan)
        assertEquals(11, plan!!.steps.size)
        assertEquals(ContentProductionPlanner.State.REQUIRES_USER_REVIEW,
            plan.steps.first { it.stage == ContentProductionPlanner.Stage.IMAGE_RIGHTS_REVIEW }.state)
        assertEquals(ContentProductionPlanner.State.BLOCKED,
            plan.steps.first { it.stage == ContentProductionPlanner.Stage.PUBLISH }.state)
    }
}
