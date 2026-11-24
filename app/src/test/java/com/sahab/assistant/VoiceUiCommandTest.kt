package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceUiCommandTest {
    @Test fun showsToolsAndInterface() {
        assertEquals(VoiceUiCommand.Action.SHOW_TOOLS,VoiceUiCommand.parse("أظهر الأدوات"))
        assertEquals(VoiceUiCommand.Action.SHOW_TOOLS,VoiceUiCommand.parse("اعرض الأزرار"))
        assertEquals(VoiceUiCommand.Action.SHOW_TOOLS,VoiceUiCommand.parse("أظهر الواجهة"))
        assertEquals(VoiceUiCommand.Action.SHOW_TOOLS,VoiceUiCommand.parse("غير الواجهة"))
    }
    @Test fun opensDedicatedPanels() {
        assertEquals(VoiceUiCommand.Action.SHOW_SETTINGS,VoiceUiCommand.parse("افتح الإعدادات"))
        assertEquals(VoiceUiCommand.Action.SHOW_LEARNING,VoiceUiCommand.parse("أظهر ذاكرة التعلم"))
        assertEquals(VoiceUiCommand.Action.SHOW_DIAGNOSTICS,VoiceUiCommand.parse("اعرض التشخيص"))
    }
    @Test fun hidesControls() {
        assertEquals(VoiceUiCommand.Action.HIDE,VoiceUiCommand.parse("أخفِ الأزرار"))
        assertEquals(VoiceUiCommand.Action.HIDE,VoiceUiCommand.parse("أخفِ الأدوات"))
        assertEquals(VoiceUiCommand.Action.HIDE,VoiceUiCommand.parse("أخفِ الواجهة"))
    }
    @Test fun leavesOtherCommandsAlone() {
        assertNull(VoiceUiCommand.parse("افتح يوتيوب"))
        assertNull(VoiceUiCommand.parse("كم الوقت الآن"))
    }
}
