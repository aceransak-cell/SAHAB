package com.sahab.assistant

/**
 * Compatibility adapter from existing parser/planner models to the universal
 * interaction vocabulary. Null means the command belongs to another subsystem
 * and must not be coerced into a text interaction.
 */
internal object UniversalInteractionActionMapper {

    fun fromTaskAction(action: SahabTaskAction): UniversalInteractionAction =
        when (action) {
            SahabTaskAction.OpenChatGPT,
            is SahabTaskAction.OpenInstalledApp -> UniversalInteractionAction.OPEN_APP

            is SahabTaskAction.ClickScreenElement -> UniversalInteractionAction.CLICK
            is SahabTaskAction.OpenUrl -> UniversalInteractionAction.OPEN_URL
            is SahabTaskAction.TypeText -> UniversalInteractionAction.WRITE
            SahabTaskAction.SendMessage -> UniversalInteractionAction.SEND
            is SahabTaskAction.SearchInApp,
            is SahabTaskAction.SearchCurrentApp -> UniversalInteractionAction.SEARCH
        }

    fun fromCommand(command: SahabCommand): UniversalInteractionAction? =
        when (command) {
            is SahabCommand.TypeText -> UniversalInteractionAction.WRITE
            SahabCommand.SendMessage -> UniversalInteractionAction.SEND
            SahabCommand.PasteIntoField -> UniversalInteractionAction.WRITE
            SahabCommand.CopySelection,
            SahabCommand.CopyChatGptCodeBlock -> UniversalInteractionAction.COPY
            SahabCommand.SelectAllText,
            is SahabCommand.SelectTextRange -> UniversalInteractionAction.SELECT
            SahabCommand.DeletePreviousWord,
            SahabCommand.DeleteSelection,
            SahabCommand.DeleteAllText -> UniversalInteractionAction.DELETE
            SahabCommand.InsertNewLine -> UniversalInteractionAction.INSERT
            is SahabCommand.ReplaceText -> UniversalInteractionAction.REPLACE
            SahabCommand.UndoTextEdit -> UniversalInteractionAction.UNDO
            is SahabCommand.FormatText -> UniversalInteractionAction.FORMAT
            is SahabCommand.Tap,
            SahabCommand.TapReference,
            is SahabCommand.TapOrdinal -> UniversalInteractionAction.CLICK
            is SahabCommand.LongPress -> UniversalInteractionAction.LONG_PRESS
            is SahabCommand.Drag -> UniversalInteractionAction.DRAG
            is SahabCommand.Scroll -> UniversalInteractionAction.SCROLL
            SahabCommand.OpenChatGPT,
            SahabCommand.OpenChatGPTAndTermux,
            SahabCommand.ReturnToPreviousApp -> UniversalInteractionAction.OPEN_APP
            is SahabCommand.Navigate -> UniversalInteractionAction.NAVIGATE
            is SahabCommand.MediaControl,
            is SahabCommand.PlayMusic -> UniversalInteractionAction.MEDIA_CONTROL
            else -> null
        }
}
