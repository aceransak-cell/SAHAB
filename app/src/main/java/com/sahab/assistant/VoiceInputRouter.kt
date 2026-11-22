package com.sahab.assistant

import android.content.Context

/**
 * Routes recognized speech through dictation policy, UI commands, brain
 * interpretation, dialogue context, and the service's execution callbacks.
 */
internal class VoiceInputRouter(
    private val context: Context,
    private val saveStatus: (String) -> Unit,
    private val isDictationMode: () -> Boolean,
    private val setDictationMode: (Boolean) -> Unit,
    private val isTaskRunning: () -> Boolean,
    private val executePlan: (SahabTaskPlan) -> Unit,
    private val executeCommand: (SahabCommand, String) -> Unit
) {

    fun handle(spoken: String) {
        if (spoken.isBlank()) return
        val dictationWasActive = isDictationMode()
        val focusedFieldAvailable = !dictationWasActive ||
            SahabAccessibilityService.hasFocusedTextField()
        if (dictationWasActive && !focusedFieldAvailable) {
            setDictationMode(false)
            saveStatus("انتهى الإملاء لأن حقل الكتابة لم يعد نشطاً.")
        }

        // Wake words are optional: explicit commands remain executable without them.
        val commandInput = DictationModePolicy.stripWakePrefix(spoken)
        if (!dictationWasActive) {
            val visualDesign = SahabHologramStyleCommand.parse(commandInput)
            if (visualDesign != null) {
                context.getSharedPreferences(
                    SahabVoiceService.PREFS,
                    Context.MODE_PRIVATE
                ).edit().putString(SahabHologramView.PREFS_KEY, visualDesign.key).apply()
                saveStatus("اعتمدت تصميم سحاب: ${visualDesign.spokenName}.")
                return
            }

            val uiAction = VoiceUiCommand.parse(commandInput)
            if (uiAction != null) {
                context.getSharedPreferences(
                    SahabVoiceService.PREFS,
                    Context.MODE_PRIVATE
                ).edit().putString(SahabVoiceService.KEY_UI_PANEL, uiAction.panel).apply()
                saveStatus(when (uiAction) {
                    VoiceUiCommand.Action.HIDE ->
                        "أخفيت أدوات الواجهة. يمكنك استدعاؤها صوتياً متى احتجتها."
                    VoiceUiCommand.Action.SHOW_TOOLS -> "أظهرت أدوات سحاب."
                    VoiceUiCommand.Action.SHOW_SETTINGS -> "فتحت لوحة الإعدادات."
                    VoiceUiCommand.Action.SHOW_LEARNING -> "أظهرت لوحة ذاكرة التعلم."
                    VoiceUiCommand.Action.SHOW_DIAGNOSTICS -> "أظهرت لوحة التشخيص."
                })
                return
            }
        }

        if (commandInput.isBlank()) {
            saveStatus("تفضل، أنا أسمعك.")
            return
        }

        val interpretation = SahabBrain.interpret(commandInput)
        val executeDuringDictation = !dictationWasActive ||
            DictationModePolicy.shouldExecute(
                spoken,
                interpretation.command,
                interpretation.taskPlan != null
            )

        if (dictationWasActive && !executeDuringDictation) {
            val appended = focusedFieldAvailable &&
                SahabAccessibilityService.appendText(VoiceCommandParser.removeEmoji(spoken))
            if (appended) {
                saveStatus("تمت إضافة الكلام إلى النص.")
            } else {
                setDictationMode(false)
                saveStatus("انتهى الإملاء؛ لم أتعرف على حقل كتابة نشط.")
            }
            return
        }

        if (dictationWasActive && !focusedFieldAvailable &&
            !DictationModePolicy.isAlwaysAllowed(interpretation.command)
        ) {
            saveStatus("انتهى الإملاء. لم أنفذ العبارة كأمر لأن حقل الكتابة لم يعد نشطاً.")
            return
        }

        if (dictationWasActive &&
            !DictationModePolicy.isAlwaysAllowed(interpretation.command)
        ) {
            setDictationMode(false)
        }

        saveStatus("استلمت أمراً صوتياً؛ أحلله الآن.")
        val currentPackage = SahabAccessibilityService.currentPackage()
        val priorContext = DialogueContextMemory.current(currentPackage)
        if (!isTaskRunning() ||
            interpretation.command == SahabCommand.StopListening ||
            interpretation.command == SahabCommand.CancelTask
        ) {
            when {
                interpretation.command == SahabCommand.TapReference && priorContext == null ->
                    saveStatus("لا يوجد مرجع حديث وواضح على الشاشة. اقرأ النتائج أو حدد عنصراً أولاً.")
                interpretation.taskPlan != null -> {
                    DialogueContextMemory.record(
                        interpretation,
                        currentPackage,
                        SahabAccessibilityService.currentScreenSignature()
                    )
                    executePlan(interpretation.taskPlan)
                }
                interpretation.requiresClarification ->
                    saveStatus("لم أفهم الهدف المقصود. اذكر اسم التطبيق أو العنصر أو النص المطلوب.")
                else -> {
                    DialogueContextMemory.record(
                        interpretation,
                        currentPackage,
                        SahabAccessibilityService.currentScreenSignature()
                    )
                    executeCommand(interpretation.command, commandInput)
                }
            }
        }
    }
}
