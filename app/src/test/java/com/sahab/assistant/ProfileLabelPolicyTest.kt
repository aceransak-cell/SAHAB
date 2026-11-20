package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileLabelPolicyTest {
    @Test fun labelsCurrentAndManagedProfiles() {
        assertEquals("الشخصي", ProfileLabelPolicy.label(null, true, 0))
        assertEquals("ملف العمل", ProfileLabelPolicy.label("android.os.usertype.profile.MANAGED", false, 1))
    }

    @Test fun labelsCloneAndPrivateProfiles() {
        assertEquals("نسخة مستنسخة", ProfileLabelPolicy.label("android.os.usertype.profile.CLONE", false, 1))
        assertEquals("المساحة الخاصة", ProfileLabelPolicy.label("android.os.usertype.profile.PRIVATE", false, 1))
    }

    @Test fun givesUnknownProfilesStableDistinctLabels() {
        assertEquals("ملف إضافي 2", ProfileLabelPolicy.label(null, false, 2))
    }
}
