package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UniversalInteractionActionMapperTest {

    @Test
    fun mapsEveryTaskActionWithoutChangingItsIntent() {
        assertEquals(
            UniversalInteractionAction.NAVIGATE,
            UniversalInteractionActionMapper.fromTaskAction(SahabTaskAction.OpenChatGPT)
        )
        assertEquals(
            UniversalInteractionAction.NAVIGATE,
            UniversalInteractionActionMapper.fromTaskAction(SahabTaskAction.OpenInstalledApp("Telegram"))
        )
        assertEquals(
            UniversalInteractionAction.NAVIGATE,
            UniversalInteractionActionMapper.fromTaskAction(SahabTaskAction.ClickScreenElement("Search"))
        )
        assertEquals(
            UniversalInteractionAction.NAVIGATE,
            UniversalInteractionActionMapper.fromTaskAction(SahabTaskAction.OpenUrl("https://example.com", "site"))
        )
        assertEquals(
            UniversalInteractionAction.WRITE,
            UniversalInteractionActionMapper.fromTaskAction(SahabTaskAction.TypeText("hello"))
        )
        assertEquals(
            UniversalInteractionAction.SEND,
            UniversalInteractionActionMapper.fromTaskAction(SahabTaskAction.SendMessage)
        )
        assertEquals(
            UniversalInteractionAction.SEARCH,
            UniversalInteractionActionMapper.fromTaskAction(SahabTaskAction.SearchInApp("YouTube", "music"))
        )
        assertEquals(
            UniversalInteractionAction.SEARCH,
            UniversalInteractionActionMapper.fromTaskAction(SahabTaskAction.SearchCurrentApp("music"))
        )
    }

    @Test
    fun mapsExistingTextEditingCommandsToSpecificActions() {
        val cases = listOf(
            SahabCommand.TypeText("hello") to UniversalInteractionAction.WRITE,
            SahabCommand.PasteIntoField to UniversalInteractionAction.WRITE,
            SahabCommand.SendMessage to UniversalInteractionAction.SEND,
            SahabCommand.CopySelection to UniversalInteractionAction.COPY,
            SahabCommand.CopyChatGptCodeBlock to UniversalInteractionAction.COPY,
            SahabCommand.SelectAllText to UniversalInteractionAction.SELECT,
            SahabCommand.SelectTextRange("a", "b") to UniversalInteractionAction.SELECT,
            SahabCommand.DeletePreviousWord to UniversalInteractionAction.DELETE,
            SahabCommand.DeleteSelection to UniversalInteractionAction.DELETE,
            SahabCommand.DeleteAllText to UniversalInteractionAction.DELETE,
            SahabCommand.InsertNewLine to UniversalInteractionAction.INSERT,
            SahabCommand.ReplaceText("old", "new") to UniversalInteractionAction.REPLACE,
            SahabCommand.UndoTextEdit to UniversalInteractionAction.UNDO,
            SahabCommand.Tap("Search") to UniversalInteractionAction.NAVIGATE,
            SahabCommand.Navigate(SahabCommand.Navigation.BACK) to UniversalInteractionAction.NAVIGATE
        )
        cases.forEach { (command, expected) ->
            assertEquals(expected, UniversalInteractionActionMapper.fromCommand(command))
        }
    }

    @Test
    fun leavesUnrelatedSystemAndMediaCommandsOutsideTextInteractionLayer() {
        assertNull(UniversalInteractionActionMapper.fromCommand(SahabCommand.BrightnessUp))
        assertNull(
            UniversalInteractionActionMapper.fromCommand(
                SahabCommand.MediaControl(SahabCommand.MediaAction.PLAY)
            )
        )
        assertNull(UniversalInteractionActionMapper.fromCommand(SahabCommand.ReadScreen))
        assertNull(UniversalInteractionActionMapper.fromCommand(SahabCommand.CancelTask))
    }

    @Test
    fun sendingRemainsDistinctFromWriting() {
        assertEquals(
            UniversalInteractionAction.WRITE,
            UniversalInteractionActionMapper.fromCommand(SahabCommand.TypeText("hello"))
        )
        assertEquals(
            UniversalInteractionAction.SEND,
            UniversalInteractionActionMapper.fromCommand(SahabCommand.SendMessage)
        )
    }
}


class UniversalInteractionFormattingMapperTest {
    @Test
    fun mapsFormattingIntentToFormatWithoutClaimingExecution() {
        SahabCommand.TextFormatStyle.values().forEach { style ->
            assertEquals(UniversalInteractionAction.FORMAT,
                UniversalInteractionActionMapper.fromCommand(SahabCommand.FormatText(style)))
        }
    }
}
