package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserTabPolicyTest {
    @Test fun restrictsTabActionsToKnownBrowsers() {
        assertTrue(BrowserTabPolicy.supports("com.android.chrome"))
        assertTrue(BrowserTabPolicy.supports("org.mozilla.firefox"))
        assertFalse(BrowserTabPolicy.supports("com.whatsapp"))
        assertFalse(BrowserTabPolicy.supports(null))
    }

    @Test fun exposesExplicitAccessibleLabelsOnly() {
        assertTrue(BrowserTabPolicy.labels(SahabCommand.BrowserTabAction.OPEN_NEW).contains("New tab"))
        assertTrue(BrowserTabPolicy.labels(SahabCommand.BrowserTabAction.CLOSE_CURRENT).contains("Close tab"))
        assertTrue(BrowserTabPolicy.labels(SahabCommand.BrowserTabAction.NEXT).contains("Next tab"))
        assertTrue(BrowserTabPolicy.labels(SahabCommand.BrowserTabAction.PREVIOUS).contains("Previous tab"))
    }
}
