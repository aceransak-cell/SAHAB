package com.sahab.assistant

import android.content.Context

/** Routes recognized speech through dictation policy, UI commands, brain interpretation and execution. */
internal class VoiceInputRouter(
    private val context: Context,
    private val saveStatus: (String) -> Unit,
    private val isDictationMode: () -> Boolean,
    private val setDictationMode: (Boolean) -> Unit,
    private val isTaskRunning: () -> Boolean,
    private val executePlan: (SahabTaskPlan) -> Unit,
    private val executeCommand: (SahabCommand, String) -> Unit,
    private val executeAgentRequest: (String) -> Boolean
) {
    fun handle(
        spoken: String,
        dictationBindingAtRecognitionStart: DictationRecognitionBinding?
    ) {
        if (spoken.isBlank()) return
        val dictationWasActive = isDictationMode()
        // The route is fixed when recognition starts. Availability changes
        // during recognition cannot transfer this transcript to another editor.
        val imeOwnsEditor = dictationWasActive &&
            dictationBindingAtRecognitionStart?.route == UniversalInputRoute.INPUT_METHOD
        val accessibilityOwnsEditor = dictationWasActive &&
            dictationBindingAtRecognitionStart?.route == UniversalInputRoute.ACCESSIBILITY
        val expectedTarget = dictationBindingAtRecognitionStart?.target
        val focusedFieldAvailable = !dictationWasActive || when {
            imeOwnsEditor -> expectedTarget?.identifiesSameTarget(
                SahabInputMethodService.currentDictationTargetSnapshot()
            ) == true
            accessibilityOwnsEditor -> expectedTarget?.identifiesSameTarget(
                SahabAccessibilityService.focusedInteractionTargetSnapshot()
            ) == true
            else -> false
        }
        if(dictationWasActive && !focusedFieldAvailable) { setDictationMode(false); saveStatus("انتهى الإملاء لأن حقل الكتابة لم يعد نشطاً.") }
        val commandInput = DictationModePolicy.commandInput(spoken, dictationWasActive)
        if(!dictationWasActive) {
            val prefs=context.getSharedPreferences(SahabVoiceService.PREFS,Context.MODE_PRIVATE)
            val direction=SahabHologramStyleCommand.direction(commandInput)
            if(direction!=null) {
                val designs=SahabHologramView.Design.values()
                val current=SahabHologramView.Design.fromKey(prefs.getString(SahabHologramView.PREFS_KEY,"nebula"))
                val index=designs.indexOf(current).coerceAtLeast(0)
                val next=designs[(index+direction+designs.size)%designs.size]
                prefs.edit().putString(SahabHologramView.PREFS_KEY,next.key).apply()
                saveStatus("غيّرت تصميم سحاب إلى "+next.spokenName+"."); return
            }
            val design=SahabHologramStyleCommand.parse(commandInput)
            if(design!=null) { prefs.edit().putString(SahabHologramView.PREFS_KEY,design.key).apply(); saveStatus("اعتمدت تصميم سحاب: "+design.spokenName+"."); return }
            val ui=VoiceUiCommand.parse(commandInput)
            if(ui!=null) {
                prefs.edit().putString(SahabVoiceService.KEY_UI_PANEL,ui.panel).apply()
                saveStatus(when(ui) {
                    VoiceUiCommand.Action.HIDE -> "أخفيت أدوات الواجهة. يمكنك استدعاؤها صوتياً متى احتجتها."
                    VoiceUiCommand.Action.SHOW_TOOLS -> "أظهرت واجهة وأدوات سحاب."
                    VoiceUiCommand.Action.SHOW_SETTINGS -> "فتحت لوحة الإعدادات."
                    VoiceUiCommand.Action.SHOW_LEARNING -> "أظهرت لوحة ذاكرة التعلم."
                    VoiceUiCommand.Action.SHOW_DIAGNOSTICS -> "أظهرت لوحة التشخيص."
                }); return
            }
        }
        if(commandInput.isBlank()) { saveStatus("تفضل، أنا أسمعك."); return }
        val interpretation=SahabBrain.interpret(commandInput)
        val executeDuringDictation=!dictationWasActive || DictationModePolicy.shouldExecute(spoken,interpretation.command,interpretation.taskPlan!=null)
        if(dictationWasActive && !executeDuringDictation) {
            val clean=VoiceCommandParser.removeEmoji(spoken)
            val ime=if(imeOwnsEditor) SahabInputMethodService.commitTextTransaction(clean) else null
            val appended=when {
                !focusedFieldAvailable -> false
                imeOwnsEditor -> ime?.isVerifiedSuccess == true
                accessibilityOwnsEditor -> SahabAccessibilityService
                    .appendTextTransaction(clean, expectedTarget)
                    ?.isVerifiedSuccess == true
                else -> false
            }
            if(appended) saveStatus(if(imeOwnsEditor) "تم إدخال الكلام عبر لوحة سحاب والتحقق من الحقل نفسه." else "تمت إضافة الكلام إلى النص عبر إمكانية الوصول.")
            else {
                setDictationMode(false)
                saveStatus(when {
                    imeOwnsEditor && ime == null -> "انتهت جلسة لوحة سحاب قبل تأكيد الإدخال؛ أوقفت الإملاء ولم أحوّل الكتابة إلى مسار آخر."
                    ime?.outcome == ActionOutcome.AMBIGUOUS -> "قبل محرر Android الإدخال لكن تعذر التحقق من النتيجة؛ أوقفت الإملاء دون إعادة الكتابة."
                    ime?.outcome == ActionOutcome.VERIFIED_FAILURE -> "رفض مسار لوحة سحاب الإدخال الآمن؛ لم أكرر الكتابة عبر مسار آخر."
                    !focusedFieldAvailable -> "انتهى الإملاء؛ لم أتعرف على حقل كتابة نشط."
                    else -> "تعذر التحقق من إدخال النص عبر إمكانية الوصول؛ أوقفت الإملاء."
                })
            }
            return
        }
        if(dictationWasActive && !focusedFieldAvailable && !DictationModePolicy.isAlwaysAllowed(interpretation.command)) { saveStatus("انتهى الإملاء. لم أنفذ العبارة كأمر لأن حقل الكتابة لم يعد نشطاً."); return }
        if(dictationWasActive && !DictationModePolicy.isAlwaysAllowed(interpretation.command)) setDictationMode(false)
        saveStatus("استلمت أمراً صوتياً؛ أحلله الآن.")
        val currentPackage=SahabAccessibilityService.currentPackage()
        val priorContext=DialogueContextMemory.current(currentPackage)
        if(!isTaskRunning() || interpretation.command==SahabCommand.StopListening || interpretation.command==SahabCommand.CancelTask) {
            when {
                !dictationWasActive &&
                    SahabAgentOrchestrator.classify(commandInput) == SahabAgentTaskKind.WEB_RESEARCH &&
                    executeAgentRequest(commandInput) -> return
                interpretation.command==SahabCommand.TapReference && priorContext==null -> saveStatus("لا يوجد مرجع حديث وواضح على الشاشة. اقرأ النتائج أو حدد عنصراً أولاً.")
                interpretation.taskPlan!=null -> { DialogueContextMemory.record(interpretation,currentPackage,SahabAccessibilityService.currentScreenSignature()); executePlan(interpretation.taskPlan) }
                interpretation.requiresClarification -> saveStatus("لم أفهم الهدف المقصود. اذكر اسم التطبيق أو العنصر أو النص المطلوب.")
                else -> { DialogueContextMemory.record(interpretation,currentPackage,SahabAccessibilityService.currentScreenSignature()); executeCommand(interpretation.command,commandInput) }
            }
        }
    }
}
