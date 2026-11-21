package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceUiCommandTest {
    @Test
    fun showsToolsWhenRequestedInArabic() {
        assertEquals(VoiceUiCommand.Action.SHOW_TOOLS, VoiceUiCommand.parse("أظهر الأدوات"))
        assertEquals(VoiceUiCommand.Action.SHOW_TOOLS, VoiceUiCommand.parse("اعرض الأزرار"))
        assertEquals(VoiceUiCommand.Action.SHOW_TOOLS, VoiceUiCommand.parse("إظهار الأزرار"))
        assertEquals(VoiceUiCommand.Action.SHOW_TOOLS, VoiceUiCommand.parse("عرض الأدوات"))
    }

    @Test
    fun opensSettingsWithoutShowingEveryTool() {
        assertEquals(VoiceUiCommand.Action.SHOW_SETTINGS, VoiceUiCommand.parse("افتح الإعدادات"))
    }

    @Test
    fun opensLearningAndDiagnosticsPanelsIndependently() {
        assertEquals(VoiceUiCommand.Action.SHOW_LEARNING, VoiceUiCommand.parse("أظهر ذاكرة التعلم"))
        assertEquals(VoiceUiCommand.Action.SHOW_DIAGNOSTICS, VoiceUiCommand.parse("اعرض التشخيص"))
    }

    @Test
    fun hidesContextualControlsWhenRequested() {
        assertEquals(VoiceUiCommand.Action.HIDE, VoiceUiCommand.parse("أخفِ الأزرار"))
        assertEquals(VoiceUiCommand.Action.HIDE, VoiceUiCommand.parse("أخفِ الأدوات"))
        assertEquals(VoiceUiCommand.Action.HIDE, VoiceUiCommand.parse("إخفاء الأزرار"))
    }

    @Test
    fun leavesOrdinaryCommandsToTheMainBrain() {
        assertNull(VoiceUiCommand.parse("افتح يوتيوب"))
        assertNull(VoiceUiCommand.parse("كم الوقت الآن"))
    }
}
