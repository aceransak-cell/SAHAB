package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TextTargetPreparationPolicyTest {
    private fun element(
        id: String,
        editable: Boolean = true,
        focused: Boolean = false,
        visible: Boolean = true,
        enabled: Boolean = true,
        password: Boolean = false,
        label: String = "",
        hint: String = "",
        resourceId: String = "",
        bounds: ScreenElementBounds = ScreenElementBounds(0, 0, 100, 50)
    ) = ScreenElementSnapshot(
        id = id,
        parentId = null,
        depth = 1,
        className = "android.widget.EditText",
        role = "EditText",
        label = label,
        hint = hint,
        stateDescription = "",
        resourceId = resourceId,
        bounds = bounds,
        visible = visible,
        enabled = enabled,
        clickable = true,
        longClickable = false,
        focusable = true,
        focused = focused,
        accessibilityFocused = focused,
        editable = editable,
        password = password,
        checkable = false,
        checked = false,
        selected = false,
        scrollable = false,
        importantForAccessibility = true,
        actions = emptyList(),
        collectionInfo = null,
        collectionItemInfo = null,
        rangeInfo = null
    )

    private fun prepare(
        vararg elements: ScreenElementSnapshot,
        hint: String? = null
    ) = TextTargetPreparationPolicy.prepare(elements.toList(), 1000, 2000, hint)

    private fun ready(result: TextTargetPreparation) = result as TextTargetPreparation.Ready

    private fun rejected(result: TextTargetPreparation) = result as TextTargetPreparation.Rejected

    @Test fun singleUnfocusedFieldRequiresFocusBeforeWriting() {
        val result = ready(prepare(element("field")))
        assertEquals("field", result.elementId)
        assertTrue(result.requiresFocus)
    }

    @Test fun alreadyFocusedFieldNeedsNoFocusRequest() {
        val result = ready(prepare(element("field", focused = true)))
        assertEquals("field", result.elementId)
        assertFalse(result.requiresFocus)
    }

    @Test fun fieldsThatCannotReceiveInputAreNotCandidates() {
        assertEquals(
            TextTargetRejection.NO_EDITABLE_FIELD,
            rejected(prepare(element("a", editable = false))).reason
        )
        assertEquals(
            TextTargetRejection.NO_EDITABLE_FIELD,
            rejected(prepare(element("a", visible = false))).reason
        )
        assertEquals(
            TextTargetRejection.NO_EDITABLE_FIELD,
            rejected(prepare(element("a", enabled = false))).reason
        )
        assertEquals(
            TextTargetRejection.NO_EDITABLE_FIELD,
            rejected(prepare(element("readonly", editable = false, label = "عنوان"))).reason
        )
    }

    @Test fun passwordFieldIsNeverSelected() {
        assertEquals(
            TextTargetRejection.ONLY_SENSITIVE_FIELDS,
            rejected(prepare(element("secret", password = true, label = "كلمة المرور"))).reason
        )
    }

    @Test fun normalFieldWinsOverPasswordField() {
        val result = ready(
            prepare(element("secret", password = true), element("search", label = "بحث"))
        )
        assertEquals("search", result.elementId)
    }

    @Test fun sensitiveRejectionIsReportedEvenWhenGeometryIsAlsoBad() {
        val result = rejected(
            prepare(element("secret", password = true, bounds = ScreenElementBounds(0, 0, 0, 0)))
        )
        assertEquals(TextTargetRejection.ONLY_SENSITIVE_FIELDS, result.reason)
    }

    @Test fun fieldWithoutUsableGeometryIsRejected() {
        assertEquals(
            TextTargetRejection.INVALID_FIELD_GEOMETRY,
            rejected(prepare(element("a", bounds = ScreenElementBounds(10, 10, 10, 10)))).reason
        )
    }

    @Test fun fieldOutsideTheScreenIsRejected() {
        assertEquals(
            TextTargetRejection.INVALID_FIELD_GEOMETRY,
            rejected(prepare(element("a", bounds = ScreenElementBounds(2000, 3000, 2400, 3100)))).reason
        )
    }

    @Test fun uniqueFocusedFieldAmongManyWinsWithoutFocusRequest() {
        val result = ready(
            prepare(
                element("a", label = "الأول"),
                element("b", label = "الثاني", focused = true),
                element("c", label = "الثالث")
            )
        )
        assertEquals("b", result.elementId)
        assertFalse(result.requiresFocus)
    }

    @Test fun severalEligibleFieldsWithoutAnySignalAreRefusedNotGuessed() {
        val result = rejected(
            prepare(
                element("a", label = "بحث"),
                element("b", label = "تعليق"),
                element("c", label = "عنوان")
            )
        )
        assertEquals(TextTargetRejection.AMBIGUOUS_EDITABLE_FIELDS, result.reason)
        assertEquals(3, result.candidateCount)
    }

    @Test fun hintSelectsTheMatchingField() {
        val result = ready(
            prepare(
                element("a", label = "تعليق"),
                element("b", label = "بحث"),
                element("c", label = "عنوان")
            , hint = "بحث")
        )
        assertEquals("b", result.elementId)
        assertTrue(result.requiresFocus)
    }

    @Test fun hintMatchesTheHintTextAndResourceIdToo() {
        assertEquals(
            "b",
            ready(
                prepare(
                    element("a", label = "تعليق"),
                    element("b", hint = "ابحث في يوتيوب")
                , hint = "ابحث")
            ).elementId
        )
        assertEquals(
            "c",
            ready(
                prepare(
                    element("a", label = "تعليق"),
                    element("c", resourceId = "com.google.android.youtube:id/search_edit_text")
                , hint = "search_edit_text")
            ).elementId
        )
    }

    @Test fun hintUsesArabicNormalizationSoVariantSpellingsStillMatch() {
        // "البحث" carries the definite article while the hint does not.
        assertEquals(
            "b",
            ready(
                prepare(
                    element("a", label = "تعليق"),
                    element("b", label = "البحث")
                , hint = "بحث")
            ).elementId
        )
    }

    @Test fun hintThatMatchesNothingDoesNotBecomeAGuess() {
        val result = rejected(
            prepare(
                element("a", label = "بحث"),
                element("b", label = "تعليق")
            , hint = "رقم الهاتف")
        )
        assertEquals(TextTargetRejection.AMBIGUOUS_EDITABLE_FIELDS, result.reason)
    }

    @Test fun hintMatchingTwoFieldsEquallyIsStillAmbiguous() {
        val result = rejected(
            prepare(
                element("a", label = "بحث"),
                element("b", label = "بحث"),
                element("c", label = "تعليق")
            , hint = "بحث")
        )
        assertEquals(TextTargetRejection.AMBIGUOUS_EDITABLE_FIELDS, result.reason)
    }

    @Test fun exactMatchOutranksPartialContainment() {
        val result = ready(
            prepare(
                element("a", label = "بحث عن مقطع"),
                element("b", label = "بحث")
            , hint = "بحث")
        )
        assertEquals("b", result.elementId)
    }

    @Test fun singleFieldIgnoresAnUnmatchedHint() {
        val result = ready(prepare(element("only", label = "تعليق"), hint = "غير موجود"))
        assertEquals("only", result.elementId)
        assertTrue(result.requiresFocus)
    }

    @Test fun invalidScreenDimensionsAreAProgrammingError() {
        assertThrows(IllegalArgumentException::class.java) {
            TextTargetPreparationPolicy.prepare(listOf(element("a")), 0, 2000)
        }
    }

    @Test fun emptyScreenHasNoTarget() {
        assertEquals(
            TextTargetRejection.NO_EDITABLE_FIELD,
            rejected(TextTargetPreparationPolicy.prepare(emptyList(), 1000, 2000)).reason
        )
    }
}
