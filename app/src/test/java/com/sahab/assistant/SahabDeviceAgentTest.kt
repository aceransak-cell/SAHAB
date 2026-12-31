package com.sahab.assistant

import org.junit.Assert.*
import org.junit.Test

class SahabDeviceAgentTest {
    @Test fun deviceAgentOwnsOnlyDeviceTaskKind() {
        val agent = SahabDeviceAgent()
        assertTrue(agent.supports(SahabAgentTaskKind.DEVICE_TASK))
        assertFalse(agent.supports(SahabAgentTaskKind.SCREEN_UNDERSTANDING))
        assertFalse(agent.supports(SahabAgentTaskKind.WEB_RESEARCH))
    }

    @Test fun approvalDescriptionNamesTheSpecificTargetAndScrollDirection() {
        assertTrue(
            SahabDeviceAgentPolicy.actionLabel(SahabCommand.Tap("الإعدادات"))
                .contains("الإعدادات")
        )
        assertTrue(
            SahabDeviceAgentPolicy.actionLabel(
                SahabCommand.Scroll(SahabCommand.Direction.DOWN, 2)
            ).contains("DOWN")
        )
    }

    @Test fun onlyExplicitRuleBasedAccessibilityActionsAreAccepted() {
        val accepted = listOf(
            SahabCommand.Tap("الإعدادات"),
            SahabCommand.LongPress("العنصر"),
            SahabCommand.Drag("العنصر الأول", "العنصر الثاني"),
            SahabCommand.Scroll(SahabCommand.Direction.DOWN, 1),
            SahabCommand.Navigate(SahabCommand.Navigation.BACK)
        )
        accepted.forEach { command ->
            assertTrue(
                command.toString(),
                SahabDeviceAgentPolicy.isSupported(
                    ParseResult(command, 0.9f, ParseResult.Source.RULE)
                )
            )
        }
    }

    @Test fun ambiguousAndSensitiveTargetsAreRejected() {
        val rejected = listOf(
            SahabCommand.TapReference,
            SahabCommand.TapOrdinal(0),
            SahabCommand.Tap("إرسال"),
            SahabCommand.Tap("حذف الحساب"),
            SahabCommand.Tap("Pay now"),
            SahabCommand.Tap("Confirm purchase"),
            SahabCommand.Tap("Share"),
            SahabCommand.LongPress("حذف الرسائل"),
            SahabCommand.Drag("ملف", "سلة المحذوفات")
        )
        rejected.forEach { command ->
            assertFalse(
                command.toString(),
                SahabDeviceAgentPolicy.isSupported(
                    ParseResult(command, 0.99f, ParseResult.Source.RULE)
                )
            )
        }
    }

    @Test fun textEntryAndMessageSendingAreNotInDeviceAgentAllowlist() {
        val rejected = listOf(
            SahabCommand.TypeText("نص خاص"),
            SahabCommand.SendMessage,
            SahabCommand.DeleteAllText,
            SahabCommand.OpenChatGPT,
            SahabCommand.ClearDiagnostics
        )
        rejected.forEach { command ->
            assertFalse(
                command.toString(),
                SahabDeviceAgentPolicy.isSupported(
                    ParseResult(command, 0.99f, ParseResult.Source.RULE)
                )
            )
        }
    }

    @Test fun lowConfidenceAndModelProducedCommandsAreRejected() {
        val command = SahabCommand.Tap("الإعدادات")
        assertFalse(
            SahabDeviceAgentPolicy.isSupported(
                ParseResult(command, 0.74f, ParseResult.Source.RULE)
            )
        )
        assertFalse(
            SahabDeviceAgentPolicy.isSupported(
                ParseResult(command, 1.0f, ParseResult.Source.LLM)
            )
        )
    }

    @Test fun optionalPackageTargetUsesExactForegroundMatch() {
        assertTrue(SahabDeviceAgentPolicy.targetMatches(null, "com.example.app"))
        assertTrue(SahabDeviceAgentPolicy.targetMatches("", "com.example.app"))
        assertTrue(SahabDeviceAgentPolicy.targetMatches("com.example.app", "com.example.app"))
        assertFalse(SahabDeviceAgentPolicy.targetMatches("com.other.app", "com.example.app"))
        assertFalse(SahabDeviceAgentPolicy.targetMatches("com.example.app", ""))
    }

    @Test fun contextLeaseRequiresSameGenerationPackageAndWindow() {
        assertTrue(SahabDeviceAgentPolicy.sameContext(
            7L, 7L, "com.example.app", "com.example.app", 3, 3
        ))
        assertFalse(SahabDeviceAgentPolicy.sameContext(
            7L, 8L, "com.example.app", "com.example.app", 3, 3
        ))
        assertFalse(SahabDeviceAgentPolicy.sameContext(
            7L, 7L, "com.example.app", "com.other.app", 3, 3
        ))
        assertFalse(SahabDeviceAgentPolicy.sameContext(
            7L, 7L, "com.example.app", "com.example.app", 3, 4
        ))
        assertFalse(SahabDeviceAgentPolicy.sameContext(
            -1L, -1L, "com.example.app", "com.example.app", 3, 3
        ))
    }
}
