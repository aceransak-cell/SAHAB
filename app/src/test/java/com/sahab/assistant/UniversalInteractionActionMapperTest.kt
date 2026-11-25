package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UniversalInteractionActionMapperTest {

    @Test
    fun mapsEveryTaskActionWithoutChangingItsIntent() {
        assertEquals(
            UniversalInteractionAction.OPEN_APP,
            UniversalInteractionActionMapper.fromTaskAction(SahabTaskAction.OpenChatGPT)
        )
        assertEquals(
            UniversalInteractionAction.OPEN_APP,
            UniversalInteractionActionMapper.fromTaskAction(SahabTaskAction.OpenInstalledApp("Telegram"))
        )
        assertEquals(
            UniversalInteractionAction.CLICK,
            UniversalInteractionActionMapper.fromTaskAction(SahabTaskAction.ClickScreenElement("Search"))
        )
        assertEquals(
            UniversalInteractionAction.OPEN_URL,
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
            SahabCommand.Tap("Search") to UniversalInteractionAction.CLICK,
            SahabCommand.TapReference to UniversalInteractionAction.CLICK,
            SahabCommand.TapOrdinal(0) to UniversalInteractionAction.CLICK,
            SahabCommand.LongPress("menu") to UniversalInteractionAction.LONG_PRESS,
            SahabCommand.Drag("one", "two") to UniversalInteractionAction.DRAG,
            SahabCommand.Scroll(SahabCommand.Direction.DOWN, 2, 0.5f) to UniversalInteractionAction.SCROLL,
            SahabCommand.Navigate(SahabCommand.Navigation.BACK) to UniversalInteractionAction.NAVIGATE,
            SahabCommand.OpenChatGPT to UniversalInteractionAction.OPEN_APP
        )
        cases.forEach { (command, expected) ->
            assertEquals(expected, UniversalInteractionActionMapper.fromCommand(command))
        }
    }

    @Test
    fun leavesUnrelatedSystemAndMediaCommandsOutsideTextInteractionLayer() {
        assertNull(UniversalInteractionActionMapper.fromCommand(SahabCommand.BrightnessUp))
        assertEquals(
            UniversalInteractionAction.MEDIA_CONTROL,
            UniversalInteractionActionMapper.fromCommand(
                SahabCommand.MediaControl(SahabCommand.MediaAction.PLAY)
            )
        )
        assertEquals(
            UniversalInteractionAction.MEDIA_CONTROL,
            UniversalInteractionActionMapper.fromCommand(SahabCommand.PlayMusic("song"))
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
