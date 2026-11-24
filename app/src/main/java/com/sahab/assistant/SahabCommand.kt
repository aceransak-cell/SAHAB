package com.sahab.assistant

/**
 * Unified parsing result. Keeps rule diagnostics and confidence available
 * to a future LLM resolver without changing existing command consumers.
 */
data class ParseResult(
    val command: SahabCommand,
    val confidence: Float,
    val source: Source,
    val matchedRule: String? = null,
    val consumedSpan: String? = null,
    val reason: String? = null
) {
    enum class Source { RULE, LLM, HYBRID, UNKNOWN }

    val isConfident: Boolean get() = confidence >= 0.75f
    val needsLlmFallback: Boolean get() = command is SahabCommand.Unknown || confidence < 0.75f
}

/**
 * Typed command model shared by speech parsing, planning and Android execution.
 * Kept independent from Android APIs so command logic remains unit-testable.
 */
sealed class SahabCommand {
    data class Scroll(val direction: Direction, val steps: Int, val fraction: Float = 0.65f) : SahabCommand()
    data class Brightness(val percent: Int) : SahabCommand()
    data class BrightnessAdjust(val delta: Int) : SahabCommand()
    data class Volume(val percent: Int) : SahabCommand()
    data class VolumeAdjust(val delta: Int) : SahabCommand()
    data class Tap(val target: String) : SahabCommand()
    data object TapReference : SahabCommand()
    data class LongPress(val target: String) : SahabCommand()
    data class Drag(val source: String, val destination: String) : SahabCommand()
    data object DismissKeyboard : SahabCommand()
    data object CopySelection : SahabCommand()
    data object CopyChatGptCodeBlock : SahabCommand()
    data object PasteIntoField : SahabCommand()
    data object SelectAllText : SahabCommand()
    data object DeletePreviousWord : SahabCommand()
    data object DeleteSelection : SahabCommand()
    data object DeleteAllText : SahabCommand()
    data object InsertNewLine : SahabCommand()
    data object UndoTextEdit : SahabCommand()
    data class FormatText(val style: TextFormatStyle) : SahabCommand()
    enum class TextFormatStyle { BOLD, ITALIC, UNDERLINE, STRIKETHROUGH }
    data class ReplaceText(val oldText: String, val newText: String) : SahabCommand()
    data class SelectTextRange(val startText: String, val endText: String) : SahabCommand()
    data class TapOrdinal(val index: Int) : SahabCommand()
    data class TypeText(val text: String) : SahabCommand()
    data object SendMessage : SahabCommand()
    data object ReadScreen : SahabCommand()
    data object ReadResults : SahabCommand()
    data object ReadAndSummarizeCurrentArticle : SahabCommand()
    data class SearchWeb(val query: String) : SahabCommand()
    data object BrightnessUp : SahabCommand()
    data object BrightnessDown : SahabCommand()
    data object OpenChatGPT : SahabCommand()
    data object OpenChatGPTAndTermux : SahabCommand()
    data object StartQuestionCapture : SahabCommand()
    data object ImportQuestionImage : SahabCommand()
    data object StopQuestionCapture : SahabCommand()
    data class MediaControl(val action: MediaAction) : SahabCommand()
    data class PlayMusic(val query: String, val provider: MusicProvider = MusicProvider.AUTO) : SahabCommand()
    enum class MusicProvider { AUTO, YOUTUBE, YOUTUBE_MUSIC, SPOTIFY }
    enum class MediaAction { PLAY, PAUSE, NEXT_TRACK, PREVIOUS_TRACK, MUTE, UNMUTE }
    data class CallContact(val name: String) : SahabCommand()
    data object StartDictation : SahabCommand()
    data object StopDictation : SahabCommand()
    data object CancelTask : SahabCommand()
    data object StopListening : SahabCommand()
    data object ReturnToPreviousApp : SahabCommand()
    data class Navigate(val action: Navigation) : SahabCommand()
    data class SystemStatus(val kind: Kind) : SahabCommand() { enum class Kind { BATTERY, TIME } }
    data object ShowLearningSummary : SahabCommand()
    data object ClearLearningMemory : SahabCommand()
    data object ShowDiagnostics : SahabCommand()
    data object ClearDiagnostics : SahabCommand()
    data class AcademicQuestion(val query: String) : SahabCommand()
    enum class Navigation { HOME, BACK, RECENTS }
    data object Unknown : SahabCommand()
    enum class Direction { UP, DOWN, LEFT, RIGHT }
}
