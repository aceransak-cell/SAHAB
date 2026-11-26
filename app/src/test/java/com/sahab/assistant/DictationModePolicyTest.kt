package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationModePolicyTest {
    @Test fun wakeWordIsOptionalOutsideDictation() {
        assertEquals("افتح يوتيوب", DictationModePolicy.stripWakePrefix("افتح يوتيوب"))
        assertEquals("افتح يوتيوب", DictationModePolicy.stripWakePrefix("يا سحاب افتح يوتيوب"))
        assertEquals("", DictationModePolicy.stripWakePrefix("سحاب"))
    }

    @Test fun wakeOnlyUtterancesRemainLiteralDuringDictation() {
        assertEquals("سحاب", DictationModePolicy.commandInput("سحاب", dictationActive = true))
        assertEquals("يا سحاب", DictationModePolicy.commandInput("يا سحاب", dictationActive = true))
        assertEquals("سحاب", DictationModePolicy.commandInput("سحاب", dictationActive = false))
        assertEquals("افتح يوتيوب", DictationModePolicy.commandInput("يا سحاب افتح يوتيوب", dictationActive = true))
    }

    @Test fun commandLikeWordsRemainLiteralDuringDictation() {
        assertFalse(DictationModePolicy.shouldExecute(
            "افتح يوتيوب", SahabCommand.OpenChatGPT, true
        ))
    }

    @Test fun explicitWakePhraseAllowsRecognizedCommand() {
        assertTrue(DictationModePolicy.shouldExecute(
            "يا سحاب افتح يوتيوب", SahabCommand.OpenChatGPT, true
        ))
        assertEquals("افتح يوتيوب", DictationModePolicy.stripWakePrefix("يا سحاب افتح يوتيوب"))
    }

    @Test fun stopAndCancelRemainAvailableWithoutWakePhrase() {
        assertTrue(DictationModePolicy.shouldExecute(
            "إنهاء الإملاء", SahabCommand.StopDictation, false
        ))
        assertTrue(DictationModePolicy.shouldExecute(
            "ألغ المهمة", SahabCommand.CancelTask, false
        ))
    }

    @Test fun unknownSpeechIsNeverExecutedAsACommand() {
        assertFalse(DictationModePolicy.shouldExecute(
            "هذه جملة عادية", SahabCommand.Unknown, false
        ))
        assertFalse(DictationModePolicy.shouldExecute(
            "يا سحاب كلمة غير مفهومة", SahabCommand.Unknown, false
        ))
    }
}
