package com.sahab.assistant

/**
 * Action vocabulary for the universal interaction layer.
 *
 * This is an adapter-facing contract. Existing SahabCommand and SahabTaskAction
 * remain the public parsing/planning models until their callers are migrated.
 */
internal enum class UniversalInteractionAction {
    WRITE,
    SEARCH,
    CLICK,
    LONG_PRESS,
    DRAG,
    SCROLL,
    OPEN_APP,
    OPEN_URL,
    MEDIA_CONTROL,
    CUSTOM_ACTION,
    REPLACE,
    APPEND,
    INSERT,
    SELECT,
    DELETE,
    FORMAT,
    COPY,
    UNDO,
    SEND,
    SUBMIT,
    STRUCTURED_INPUT,
    NAVIGATE
}

internal enum class UniversalInputRoute {
    ACCESSIBILITY,
    INPUT_METHOD,
    CLIPBOARD,
    NONE
}

internal enum class InteractionFieldSensitivity {
    NORMAL,
    PASSWORD,
    ONE_TIME_CODE,
    PROTECTED,
    UNKNOWN
}

/** Immutable screen coordinates; avoids retaining mutable Android Rect objects. */
internal data class InteractionBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val isValid: Boolean
        get() = right > left && bottom > top
}

/**
 * A short-lived identity snapshot for one Accessibility editor.
 *
 * The generation is supplied by the service lifecycle owner. A target is never
 * considered the same after a window/focus generation change, even if its view
 * ID and coordinates happen to be reused.
 */
internal data class InteractionTargetSnapshot(
    val packageName: String,
    val windowId: Int?,
    val viewIdResourceName: String?,
    val className: String,
    val bounds: InteractionBounds?,
    val generation: Long
) {
    val isIdentifiable: Boolean
        get() = packageName.isNotBlank() &&
            generation >= 0L &&
            (
                !viewIdResourceName.isNullOrBlank() ||
                    (bounds?.isValid == true && className.isNotBlank())
                )

    fun identifiesSameTarget(other: InteractionTargetSnapshot?): Boolean {
        if (other == null || !isIdentifiable || !other.isIdentifiable) return false
        val hasStableViewId = !viewIdResourceName.isNullOrBlank() &&
            !other.viewIdResourceName.isNullOrBlank()
        val sameNodeIdentity = if (hasStableViewId) {
            viewIdResourceName == other.viewIdResourceName
        } else {
            viewIdResourceName.isNullOrBlank() &&
                other.viewIdResourceName.isNullOrBlank() &&
                bounds == other.bounds
        }
        return packageName == other.packageName &&
            windowId == other.windowId &&
            sameNodeIdentity &&
            className == other.className &&
            generation == other.generation
    }
}

/** Content-free identity for an irreversible action control such as Send. */
internal data class InteractionControlSnapshot(
    val packageName: String,
    val windowId: Int,
    val viewIdResourceName: String?,
    val className: String,
    val bounds: InteractionBounds
) {
    val isIdentifiable: Boolean
        get() = packageName.isNotBlank() && className.isNotBlank() && bounds.isValid

    fun identifiesSameControl(other: InteractionControlSnapshot?): Boolean =
        other != null && isIdentifiable && other.isIdentifiable &&
            packageName == other.packageName &&
            windowId == other.windowId &&
            viewIdResourceName == other.viewIdResourceName &&
            className == other.className &&
            bounds == other.bounds
}

/** Final fail-closed gate immediately before an irreversible message Send click. */
internal object SendDispatchPolicy {
    fun canDispatch(
        expectedPackage: String,
        currentPackage: String,
        expectedText: String,
        currentText: String,
        expectedTarget: InteractionTargetSnapshot?,
        currentTarget: InteractionTargetSnapshot?,
        expectedControl: InteractionControlSnapshot?,
        currentControl: InteractionControlSnapshot?,
        currentGeneration: Long
    ): Boolean =
        expectedPackage.isNotBlank() &&
            currentPackage == expectedPackage &&
            expectedText.isNotBlank() &&
            currentText == expectedText &&
            expectedTarget != null &&
            expectedTarget.packageName == expectedPackage &&
            expectedTarget.identifiesSameTarget(currentTarget) &&
            expectedTarget.generation == currentGeneration &&
            expectedControl != null &&
            expectedControl.packageName == expectedPackage &&
            expectedControl.identifiesSameControl(currentControl)
}

/**
 * Final freshness gate for a resolved Send control immediately before click.
 * A stale/unrefreshable node, changed identity, or lost explicit semantics fails closed.
 */
internal object SendControlFreshnessPolicy {
    fun canDispatch(
        refreshSucceeded: Boolean,
        expectedPackage: String,
        currentPackage: String,
        expectedControl: InteractionControlSnapshot?,
        currentControl: InteractionControlSnapshot?,
        visible: Boolean,
        enabled: Boolean,
        clickable: Boolean,
        explicitSendSemantics: Boolean
    ): Boolean =
        refreshSucceeded &&
            expectedPackage.isNotBlank() &&
            currentPackage == expectedPackage &&
            expectedControl != null &&
            expectedControl.packageName == expectedPackage &&
            expectedControl.identifiesSameControl(currentControl) &&
            visible && enabled && clickable && explicitSendSemantics
}

/**
 * Per-task one-shot gate for irreversible Send actions.
 *
 * A send attempt consumes the gate before dispatch and remains consumed even
 * when the result is rejected or ambiguous. Only a separately verified new
 * text-write step may arm the gate again.
 */
internal class OneShotSendAttemptGate {
    private var consumed = false

    @Synchronized
    fun tryConsume(): Boolean {
        if (consumed) return false
        consumed = true
        return true
    }

    @Synchronized
    fun armAfterVerifiedWrite() {
        consumed = false
    }

    @Synchronized
    fun isConsumed(): Boolean = consumed
}

/**
 * Live, non-content field capabilities. Unknown sensitivity fails closed.
 * supportedActions is descriptive evidence, not permission to send/submit.
 */
internal data class InteractionFieldCapabilities(
    val editable: Boolean,
    val focused: Boolean,
    val visible: Boolean,
    val enabled: Boolean,
    val multiline: Boolean,
    val supportsSelection: Boolean,
    val sensitivity: InteractionFieldSensitivity,
    val supportedActions: Set<UniversalInteractionAction>
) {
    fun canAccept(action: UniversalInteractionAction): Boolean =
        editable &&
            focused &&
            visible &&
            enabled &&
            sensitivity == InteractionFieldSensitivity.NORMAL &&
            action in supportedActions &&
            action !in setOf(
                UniversalInteractionAction.CLICK,
                UniversalInteractionAction.LONG_PRESS,
                UniversalInteractionAction.DRAG,
                UniversalInteractionAction.SCROLL,
                UniversalInteractionAction.OPEN_APP,
                UniversalInteractionAction.OPEN_URL,
                UniversalInteractionAction.MEDIA_CONTROL,
                UniversalInteractionAction.CUSTOM_ACTION,
                UniversalInteractionAction.SEND,
                UniversalInteractionAction.SUBMIT,
                UniversalInteractionAction.NAVIGATE
            )
}

/** Result metadata contains no user text, transcript, or field contents. */
internal data class UniversalInteractionResult(
    val action: UniversalInteractionAction,
    val outcome: ActionOutcome,
    val route: UniversalInputRoute,
    val target: InteractionTargetSnapshot?,
    val evidenceSource: ActionEvidenceSource,
    val reasonCode: String
) {
    val isVerifiedSuccess: Boolean
        get() = outcome == ActionOutcome.VERIFIED_SUCCESS
}


/**
 * Classification for an Accessibility mutation after Android accepted its
 * dispatch. A missing, mismatched, or target-detached postcondition is
 * ambiguous: acceptance alone cannot prove the intended edit happened.
 */
internal object AcceptedMutationPostconditionPolicy {
    fun outcome(
        sameTarget: Boolean,
        postconditionVerified: Boolean
    ): ActionOutcome =
        if (sameTarget && postconditionVerified) {
            ActionOutcome.VERIFIED_SUCCESS
        } else {
            ActionOutcome.AMBIGUOUS
        }
}

/**
 * Exact postcondition for a one-shot Accessibility text edit.
 * Text and the collapsed UTF-16 cursor must both match on the same editor.
 */
internal object TextEditPostconditionPolicy {
    fun isVerified(
        expectedText: String,
        observedText: String?,
        expectedCursor: Long,
        observedSelectionStart: Int,
        observedSelectionEnd: Int
    ): Boolean {
        if (expectedCursor < 0L || expectedCursor > expectedText.length.toLong()) return false
        val cursor = expectedCursor.toInt()
        return isSelectionVerified(
            expectedText, observedText, cursor, cursor,
            observedSelectionStart, observedSelectionEnd
        )
    }

    fun isSelectionVerified(
        expectedText: String,
        observedText: String?,
        expectedSelectionStart: Int,
        expectedSelectionEnd: Int,
        observedSelectionStart: Int,
        observedSelectionEnd: Int
    ): Boolean =
        expectedSelectionStart >= 0 &&
            expectedSelectionEnd >= expectedSelectionStart &&
            expectedSelectionEnd <= expectedText.length &&
            observedText == expectedText &&
            observedSelectionStart == expectedSelectionStart &&
            observedSelectionEnd == expectedSelectionEnd
}

/**
 * Content-free snapshot of an Android InputMethod editor session.
 *
 * The editor package and Accessibility target must agree. Selection offsets
 * are UTF-16 offsets reported by the active InputConnection. The snapshot
 * intentionally excludes EditorInfo hint text, surrounding text, and payload.
 */
internal data class InputMethodEditorSnapshot(
    val packageName: String,
    val fieldId: Int?,
    val inputType: Int,
    val selectionStart: Int,
    val selectionEnd: Int,
    val sensitivity: InteractionFieldSensitivity,
    val target: InteractionTargetSnapshot,
    val generation: Long,
    val inputConnectionAvailable: Boolean
)

/** Shared semantic sensitivity classifier for Accessibility and IME routes. */
internal object InteractionFieldSensitivityPolicy {
    private const val TYPE_MASK_CLASS = 0x0000000f
    private const val TYPE_MASK_VARIATION = 0x00000ff0
    private const val TYPE_CLASS_NUMBER = 0x00000002
    private const val TYPE_TEXT_VARIATION_PASSWORD = 0x00000080
    private const val TYPE_TEXT_VARIATION_VISIBLE_PASSWORD = 0x00000090
    private const val TYPE_TEXT_VARIATION_WEB_PASSWORD = 0x000000e0
    private const val TYPE_NUMBER_VARIATION_PASSWORD = 0x00000010

    fun classify(
        semanticHints: String,
        password: Boolean = false,
        inputType: Int? = null
    ): InteractionFieldSensitivity {
        val inputClass = inputType?.and(TYPE_MASK_CLASS)
        val variation = inputType?.and(TYPE_MASK_VARIATION)
        if (password || variation == TYPE_TEXT_VARIATION_PASSWORD ||
            variation == TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            (inputClass == TYPE_CLASS_NUMBER && variation == TYPE_NUMBER_VARIATION_PASSWORD)
        ) return InteractionFieldSensitivity.PASSWORD

        val metadata = semanticHints.lowercase()
        if (containsAny(
                metadata, "password", "passwd", "passphrase", "كلمة المرور",
                "كلمه المرور", "الرقم السري", "رقم سري", "رمز سري"
            )
        ) return InteractionFieldSensitivity.PASSWORD
        if (containsAny(
                metadata, "otp", "one-time-code", "one_time_code", "verification",
                "security code", "passcode", "sms code", "رمز التحقق",
                "رمز تحقق", "رمز لمرة واحدة", "كود التحقق", "رمز الدخول"
            )
        ) return InteractionFieldSensitivity.ONE_TIME_CODE
        if (containsAny(
                metadata, "credit card", "credit_card", "card number", "card_number",
                "cvv", "cvc", "iban", "بطاقة ائتمان", "رقم البطاقة", "رمز البطاقة"
            ) || Regex("(^|[^a-z0-9])pin([^a-z0-9]|$)").containsMatchIn(metadata)
        ) return InteractionFieldSensitivity.PROTECTED
        return InteractionFieldSensitivity.NORMAL
    }

    private fun containsAny(value: String, vararg terms: String): Boolean =
        terms.any(value::contains)
}

/**
 * Conservative admission policy used by the registered voice-first IME.
 * This is a policy gate; the service owns one-shot InputConnection dispatch.
 */
internal object InputMethodRoutePolicy {
    private const val TYPE_MASK_CLASS = 0x0000000f
    private const val TYPE_MASK_VARIATION = 0x00000ff0
    private const val TYPE_CLASS_TEXT = 0x00000001
    private const val TYPE_CLASS_NUMBER = 0x00000002
    private const val TYPE_CLASS_PHONE = 0x00000003
    private const val TYPE_CLASS_DATETIME = 0x00000004
    private const val TYPE_TEXT_VARIATION_PASSWORD = 0x00000080
    private const val TYPE_TEXT_VARIATION_VISIBLE_PASSWORD = 0x00000090
    private const val TYPE_TEXT_VARIATION_WEB_PASSWORD = 0x000000e0
    private const val TYPE_NUMBER_VARIATION_PASSWORD = 0x00000010

    /**
     * Derives sensitivity from transient EditorInfo metadata. Metadata is never
     * copied into the editor snapshot or persisted. Unrecognized hints do not
     * override the base editor-type, target-identity, and transaction checks.
     */
    fun classifySensitivity(
        inputType: Int,
        hintText: String?,
        label: String?,
        privateImeOptions: String?
    ): InteractionFieldSensitivity = InteractionFieldSensitivityPolicy.classify(
        semanticHints = listOf(hintText.orEmpty(), label.orEmpty(), privateImeOptions.orEmpty())
            .joinToString(" "),
        inputType = inputType
    )
    fun canCommitText(
        editor: InputMethodEditorSnapshot,
        textLength: Int
    ): Boolean {
        if (!editor.inputConnectionAvailable ||
            editor.packageName.isBlank() ||
            editor.packageName != editor.target.packageName ||
            !editor.target.isIdentifiable ||
            editor.generation < 0L ||
            editor.generation != editor.target.generation ||
            editor.sensitivity != InteractionFieldSensitivity.NORMAL ||
            editor.selectionStart < 0 ||
            editor.selectionEnd < editor.selectionStart ||
            textLength <= 0 ||
            textLength > 10_000
        ) return false

        val inputClass = editor.inputType and TYPE_MASK_CLASS
        if (inputClass !in setOf(
                TYPE_CLASS_TEXT,
                TYPE_CLASS_NUMBER,
                TYPE_CLASS_PHONE,
                TYPE_CLASS_DATETIME
            )
        ) return false

        val variation = editor.inputType and TYPE_MASK_VARIATION
        if (variation == TYPE_TEXT_VARIATION_PASSWORD ||
            variation == TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            (inputClass == TYPE_CLASS_NUMBER && variation == TYPE_NUMBER_VARIATION_PASSWORD)
        ) return false

        return true
    }

    /** Exact postcondition for a one-shot commitText operation. */
    fun isCommitVerified(
        expectedText: String,
        beforeSelectionStart: Int,
        observedTextBeforeCursor: String?,
        afterSelectionStart: Int,
        afterSelectionEnd: Int
    ): Boolean {
        if (expectedText.isEmpty() || expectedText.length > 10_000 ||
            beforeSelectionStart < 0
        ) return false
        val expectedCursor = beforeSelectionStart.toLong() + expectedText.length
        return expectedCursor <= Int.MAX_VALUE.toLong() &&
            observedTextBeforeCursor == expectedText &&
            afterSelectionStart.toLong() == expectedCursor &&
            afterSelectionEnd == afterSelectionStart
    }
}


/**
 * Dictation may mutate only the editor that was focused when its recognition
 * cycle began. A missing start target is never treated as a wildcard.
 */
internal data class DictationRecognitionBinding(
    val route: UniversalInputRoute,
    val target: InteractionTargetSnapshot
)

/**
 * Pins one input route and one editor target for the lifetime of a recognition
 * cycle. A later route becoming available must never receive an older transcript.
 */
internal object DictationRoutePolicy {
    fun bindAtRecognitionStart(
        imeTarget: InteractionTargetSnapshot?,
        accessibilityTarget: InteractionTargetSnapshot?
    ): DictationRecognitionBinding? = when {
        imeTarget?.isIdentifiable == true ->
            DictationRecognitionBinding(UniversalInputRoute.INPUT_METHOD, imeTarget)
        accessibilityTarget?.isIdentifiable == true ->
            DictationRecognitionBinding(UniversalInputRoute.ACCESSIBILITY, accessibilityTarget)
        else -> null
    }

    fun matchesCurrentTarget(
        binding: DictationRecognitionBinding?,
        current: InteractionTargetSnapshot?
    ): Boolean = DictationTargetPolicy.matchesRecognitionTarget(binding?.target, current)
}

internal object DictationTargetPolicy {
    fun matchesRecognitionTarget(
        expectedAtStart: InteractionTargetSnapshot?,
        current: InteractionTargetSnapshot?
    ): Boolean = expectedAtStart?.identifiesSameTarget(current) == true
}


/**
 * Strict postcondition for a one-shot clipboard paste/replace. A successful
 * result requires exact full field text and a collapsed cursor immediately
 * after the inserted clipboard payload.
 */
internal object ClipboardPastePolicy {
    fun isPreDispatchStateValid(
        expectedFieldText: String,
        observedFieldText: String,
        expectedSelectionStart: Int,
        expectedSelectionEnd: Int,
        observedSelectionStart: Int,
        observedSelectionEnd: Int,
        expectedClipboardText: String,
        observedClipboardText: String?
    ): Boolean =
        expectedFieldText == observedFieldText &&
            expectedSelectionStart >= 0 &&
            expectedSelectionEnd >= expectedSelectionStart &&
            expectedSelectionEnd <= expectedFieldText.length &&
            observedSelectionStart == expectedSelectionStart &&
            observedSelectionEnd == expectedSelectionEnd &&
            expectedClipboardText.isNotEmpty() &&
            expectedClipboardText == observedClipboardText

    /**
     * Compatibility form for callers where the complete expected field is the
     * pasted payload. Mid-field insertion must use the range-aware overload.
     */
    fun isPasteVerified(
        expectedText: String,
        observedText: String?,
        expectedCursor: Long,
        observedSelectionStart: Int,
        observedSelectionEnd: Int
    ): Boolean = isPasteVerified(
        expectedText = expectedText,
        observedText = observedText,
        expectedCursor = expectedCursor,
        observedSelectionStart = observedSelectionStart,
        observedSelectionEnd = observedSelectionEnd,
        expectedPayloadStart = 0,
        expectedPayloadLength = expectedText.length
    )

    /**
     * Verifies the exact resulting field and that the collapsed cursor is
     * immediately after the inserted clipboard payload, including mid-field pastes.
     */
    fun isPasteVerified(
        expectedText: String,
        observedText: String?,
        expectedCursor: Long,
        observedSelectionStart: Int,
        observedSelectionEnd: Int,
        expectedPayloadStart: Int,
        expectedPayloadLength: Int
    ): Boolean {
        val payloadEnd = expectedPayloadStart.toLong() + expectedPayloadLength.toLong()
        return expectedText.isNotEmpty() &&
            expectedText.length <= 100_000 &&
            observedText == expectedText &&
            expectedPayloadStart >= 0 &&
            expectedPayloadLength > 0 &&
            payloadEnd <= expectedText.length.toLong() &&
            expectedCursor == payloadEnd &&
            expectedCursor in 0L..Int.MAX_VALUE.toLong() &&
            observedSelectionStart.toLong() == expectedCursor &&
            observedSelectionEnd == observedSelectionStart
    }
}

/** Resolves an explicit copy request to the focused editor's selection or full value. */
internal object ClipboardCopyPolicy {
    fun resolveText(
        fieldText: String?,
        selectionStart: Int,
        selectionEnd: Int,
        maxChars: Int = 100_000
    ): String? {
        val value = fieldText ?: return null
        if (value.isBlank() || maxChars <= 0 || value.length > maxChars) return null
        if (selectionStart == -1 && selectionEnd == -1) return value
        if (selectionStart !in 0..value.length ||
            selectionEnd !in selectionStart..value.length
        ) return null
        val selected = if (selectionStart == selectionEnd) {
            value
        } else {
            value.substring(selectionStart, selectionEnd)
        }
        return selected.takeIf { it.isNotBlank() && it.length <= maxChars }
    }
}
