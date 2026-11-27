package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SahabTaskPlannerTest {
    @Test
    fun explicitWriteThenSendTargetsMessageFieldAndSendsWithoutConfirmationStep() {
        val plan = SahabTaskPlanner.plan("اكتب مرحباً في حقل الرسالة ثم أرسل")

        assertEquals(
            listOf(
                SahabTaskAction.TypeText("مرحباً"),
                SahabTaskAction.SendMessage
            ),
            plan?.actions
        )
    }

    @Test
    fun acceptsFieldFirstWordingAndPreservesVerbatimText() {
        val plan = SahabTaskPlanner.plan("اكتب في حقل الرسالة أهلاً بك يا صديقي ثم اضغط زر الإرسال")

        assertEquals(
            listOf(
                SahabTaskAction.TypeText("أهلاً بك يا صديقي"),
                SahabTaskAction.SendMessage
            ),
            plan?.actions
        )
    }

    @Test
    fun acceptsEnterTextAndPressSendWording() {
        val plan = SahabTaskPlanner.plan("أدخل النص ثم اضغط زر الإرسال")

        assertEquals(
            listOf(
                SahabTaskAction.TypeText("النص"),
                SahabTaskAction.SendMessage
            ),
            plan?.actions
        )
    }

    @Test
    fun typingAloneNeverCreatesAnImplicitSendAction() {
        assertNull(SahabTaskPlanner.plan("اكتب كلمة المرور"))
    }

    @Test
    fun sendMessageMustBeTheFinalActionBecauseItsHandlerCompletesTheTask() {
        val actions = listOf(
            SahabTaskAction.TypeText("رسالة"),
            SahabTaskAction.SendMessage,
            SahabTaskAction.OpenInstalledApp("Telegram")
        )
        val plan = SahabTaskPlan(
            description = "إرسال ثم فتح تطبيق",
            actions = actions,
            graph = SahabTaskGraph.linear(actions)
        )

        assertNull(plan.orderedActionsOrNull())
    }

    @Test
    fun sendMessageIsAllowedWhenItIsTheFinalAction() {
        val actions = listOf(
            SahabTaskAction.TypeText("رسالة"),
            SahabTaskAction.SendMessage
        )
        val plan = SahabTaskPlan(
            description = "كتابة وإرسال",
            actions = actions,
            graph = SahabTaskGraph.linear(actions)
        )

        assertEquals(actions, plan.orderedActionsOrNull())
    }
}
