package com.sahab.assistant

import android.content.Intent
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Optional voice-first IME adapter. It does not own speech recognition:
 * the existing SahabVoiceService supplies speech and this service commits
 * verified text through the current InputConnection.
 */
class SahabInputMethodService : InputMethodService() {
    private var inputSessionActive = false
    private var dictationTarget: InteractionTargetSnapshot? = null
    private var statusView: TextView? = null

    private data class EditorState(
        val info: EditorInfo,
        val connection: InputConnection,
        val extracted: ExtractedText,
        val snapshot: InteractionTargetSnapshot,
        val descriptor: InputMethodEditorSnapshot
    )

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        if (dictationTarget != null) stopDictation()
        inputSessionActive = true
        statusView?.text = if (inputSessionActive) {
            "سحاب جاهز للإملاء"
        } else {
            "لا يوجد حقل إدخال نشط"
        }
    }

    override fun onFinishInput() {
        if (dictationTarget != null) stopDictation()
        inputSessionActive = false
        dictationTarget = null
        statusView?.text = "انتهى حقل الإدخال"
        super.onFinishInput()
    }

    override fun onCreateInputView(): View {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(20, 12, 20, 12)
            setBackgroundColor(Color.rgb(8, 18, 38))
        }
        statusView = TextView(this).apply {
            text = "سحاب — الإدخال الصوتي"
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(8, 8, 8, 8)
        }
        val dictateButton = Button(this).apply {
            text = "ابدأ الإملاء الصوتي"
            setOnClickListener {
                if (startDictationForCurrentEditor()) {
                    statusView?.text = "بدأ سحاب الإملاء لهذا الحقل؛ تحدث الآن"
                } else {
                    statusView?.text = "تعذر تثبيت جلسة آمنة لهذا الحقل؛ لم يبدأ الإملاء"
                }
            }
        }
        val stopDictationButton = Button(this).apply {
            text = "إيقاف الإملاء"
            setOnClickListener {
                stopDictation()
                statusView?.text = "أوقفت الإملاء لهذا الحقل"
            }
        }
        panel.addView(
            statusView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        panel.addView(
            dictateButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        panel.addView(
            stopDictationButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        return panel
    }

    private fun startDictationForCurrentEditor(): Boolean {
        val editor = readEditorState() ?: return false
        if (!InputMethodRoutePolicy.canCommitText(editor.descriptor, 1)) return false
        dictationTarget = editor.snapshot
        return try {
            val intent = Intent(this, SahabVoiceService::class.java)
                .setAction(SahabVoiceService.ACTION_START_DICTATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            true
        } catch (_: Exception) {
            dictationTarget = null
            false
        }
    }

    private fun stopDictation() {
        dictationTarget = null
        try {
            startService(
                Intent(this, SahabVoiceService::class.java)
                    .setAction(SahabVoiceService.ACTION_STOP_DICTATION)
            )
        } catch (_: Exception) {
            // Clearing the local target is the important safety boundary.
        }
    }

    private fun readEditorState(): EditorState? {
        if (!inputSessionActive) return null
        val info = currentInputEditorInfo ?: return null
        val connection = currentInputConnection ?: return null
        val packageName = info.packageName?.takeIf { it.isNotBlank() } ?: return null
        val extracted = connection.getExtractedText(ExtractedTextRequest(), 0) ?: return null
        val target = SahabAccessibilityService.focusedInteractionTargetSnapshotForPackage(packageName)
            ?: return null
        val descriptor = InputMethodEditorSnapshot(
            packageName = packageName,
            fieldId = info.fieldId,
            inputType = info.inputType,
            selectionStart = extracted.selectionStart,
            selectionEnd = extracted.selectionEnd,
            sensitivity = InputMethodRoutePolicy.classifySensitivity(
                inputType = info.inputType,
                hintText = info.hintText?.toString(),
                label = info.label?.toString(),
                privateImeOptions = info.privateImeOptions
            ),
            target = target,
            generation = target.generation,
            inputConnectionAvailable = true
        )
        return EditorState(info, connection, extracted, target, descriptor)
    }

    private fun sameEditor(before: EditorState, after: EditorState): Boolean =
        before.info.packageName == after.info.packageName &&
            before.info.fieldId == after.info.fieldId &&
            before.info.inputType == after.info.inputType &&
            before.snapshot.identifiesSameTarget(after.snapshot) &&
            before.descriptor.generation == after.descriptor.generation

    private fun result(
        outcome: ActionOutcome,
        target: InteractionTargetSnapshot?,
        reason: String,
        evidence: ActionEvidenceSource = ActionEvidenceSource.NONE
    ) = UniversalInteractionResult(
        action = UniversalInteractionAction.WRITE,
        outcome = outcome,
        route = UniversalInputRoute.INPUT_METHOD,
        target = target,
        evidenceSource = evidence,
        reasonCode = reason
    )

    /**
     * One-shot InputConnection commit. Accepted-but-unverifiable commits are
     * AMBIGUOUS and are never retried through Accessibility or clipboard.
     */
    internal fun commitTextTransaction(value: String): UniversalInteractionResult {
        if (value.isEmpty() || value.length > 10_000) {
            return result(ActionOutcome.VERIFIED_FAILURE, null, "INVALID_TEXT_LENGTH")
        }
        val before = readEditorState()
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, "NO_ACTIVE_INPUT_EDITOR")
        val sessionTarget = dictationTarget
            ?: return result(ActionOutcome.VERIFIED_FAILURE, before.snapshot, "NO_BOUND_DICTATION_SESSION")
        if (!sessionTarget.identifiesSameTarget(before.snapshot)) {
            return result(ActionOutcome.VERIFIED_FAILURE, before.snapshot, "DICTATION_TARGET_CHANGED")
        }
        if (!InputMethodRoutePolicy.canCommitText(before.descriptor, value.length)) {
            return result(ActionOutcome.VERIFIED_FAILURE, before.snapshot, "INPUT_METHOD_POLICY_REJECTED")
        }

        return InteractionSessionCoordinator.withLease(
            before.snapshot,
            UniversalInputRoute.INPUT_METHOD,
            onBusy = {
                result(ActionOutcome.VERIFIED_FAILURE, before.snapshot, "INTERACTION_SESSION_BUSY")
            }
        ) {
            var dispatchStarted = false
            try {
                val current = readEditorState()
                    ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, before.snapshot, "EDITOR_LOST_BEFORE_COMMIT")
                if (!sameEditor(before, current) ||
                    current.descriptor.selectionStart != before.descriptor.selectionStart ||
                    current.descriptor.selectionEnd != before.descriptor.selectionEnd ||
                    !InputMethodRoutePolicy.canCommitText(current.descriptor, value.length)
                ) {
                    return@withLease result(ActionOutcome.VERIFIED_FAILURE, before.snapshot, "EDITOR_CHANGED_BEFORE_COMMIT")
                }

                dispatchStarted = true
                val accepted = current.connection.commitText(value, 1)
                if (!accepted) {
                    return@withLease result(ActionOutcome.VERIFIED_FAILURE, before.snapshot, "INPUT_CONNECTION_REJECTED")
                }

                val after = readEditorState()
                    ?: return@withLease result(ActionOutcome.AMBIGUOUS, before.snapshot, "EDITOR_UNAVAILABLE_AFTER_COMMIT")
                if (!sameEditor(before, after)) {
                    return@withLease result(ActionOutcome.AMBIGUOUS, before.snapshot, "EDITOR_CHANGED_AFTER_COMMIT")
                }

                val insertedText = after.connection.getTextBeforeCursor(value.length, 0)?.toString()
                val verified = InputMethodRoutePolicy.isCommitVerified(
                    expectedText = value,
                    beforeSelectionStart = before.descriptor.selectionStart,
                    observedTextBeforeCursor = insertedText,
                    afterSelectionStart = after.extracted.selectionStart,
                    afterSelectionEnd = after.extracted.selectionEnd
                )
                if (verified) {
                    result(
                        ActionOutcome.VERIFIED_SUCCESS,
                        before.snapshot,
                        "INPUT_CONNECTION_TEXT_VERIFIED",
                        ActionEvidenceSource.FOCUSED_TEXT
                    )
                } else {
                    result(ActionOutcome.AMBIGUOUS, before.snapshot, "INPUT_CONNECTION_POSTCONDITION_UNVERIFIED")
                }
            } catch (_: Exception) {
                result(
                    if (dispatchStarted) ActionOutcome.AMBIGUOUS else ActionOutcome.VERIFIED_FAILURE,
                    before.snapshot,
                    if (dispatchStarted) "INPUT_CONNECTION_EXCEPTION_AFTER_DISPATCH" else "INPUT_CONNECTION_PRECONDITION_EXCEPTION"
                )
            }
        }
    }

    override fun onDestroy() {
        if (dictationTarget != null) stopDictation()
        inputSessionActive = false
        dictationTarget = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var instance: SahabInputMethodService? = null

        fun hasActiveEditor(): Boolean = instance?.inputSessionActive == true

        internal fun currentDictationTargetSnapshot(): InteractionTargetSnapshot? {
            val service = instance?.takeIf { it.inputSessionActive } ?: return null
            val boundTarget = service.dictationTarget ?: return null
            val currentTarget = service.readEditorState()?.snapshot ?: return null
            return boundTarget.takeIf { it.identifiesSameTarget(currentTarget) }
        }

        internal fun commitTextTransaction(value: String): UniversalInteractionResult? =
            instance?.takeIf { it.inputSessionActive }?.commitTextTransaction(value)
    }
}
