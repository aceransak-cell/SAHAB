package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTaskActionVerifierTest {
    @Test
    fun typedTextRequiresExactTextAndSamePackage() {
        assertTrue(VoiceTaskActionVerifier.typedTextMatches("hello", " hello ", "app", "app"))
        assertFalse(VoiceTaskActionVerifier.typedTextMatches("hello", "hello!", "app", "app"))
        assertFalse(VoiceTaskActionVerifier.typedTextMatches("hello", "hello", "app", "other"))
    }

    @Test
    fun sendingRequiresTheExactTextInTheSameNonBlankPackage() {
        assertTrue(VoiceTaskActionVerifier.canSendTypedMessage("hello", "app", "app", "hello"))
        assertFalse(VoiceTaskActionVerifier.canSendTypedMessage("hello", "app", "other", "hello"))
        assertFalse(VoiceTaskActionVerifier.canSendTypedMessage("hello", "app", "app", "different"))
        assertFalse(VoiceTaskActionVerifier.canSendTypedMessage("", "app", "app", ""))
    }

    @Test
    fun sendVerificationRequiresChangedSignatureAndVisibleText() {
        assertTrue(VoiceTaskActionVerifier.messageSendVerified("before", "after", "hello", true))
        assertFalse(VoiceTaskActionVerifier.messageSendVerified("before", "before", "hello", true))
        assertFalse(VoiceTaskActionVerifier.messageSendVerified("before", "after", "hello", false))
        assertFalse(VoiceTaskActionVerifier.messageSendVerified("before", "after", "", true))
    }

    @Test
    fun searchVerificationRequiresSubmittedNonEmptyResults() {
        assertTrue(VoiceTaskActionVerifier.searchResultsVerified(true, 1))
        assertFalse(VoiceTaskActionVerifier.searchResultsVerified(false, 2))
        assertFalse(VoiceTaskActionVerifier.searchResultsVerified(true, 0))
    }
}
