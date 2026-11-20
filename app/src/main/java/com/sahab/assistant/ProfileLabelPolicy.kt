package com.sahab.assistant

object ProfileLabelPolicy {
    fun label(userType: String?, isCurrentUser: Boolean, profileOrdinal: Int): String {
        if (isCurrentUser) return "الشخصي"
        val type = userType.orEmpty().uppercase()
        return when {
            type.endsWith("MANAGED") -> "ملف العمل"
            type.endsWith("CLONE") -> "نسخة مستنسخة"
            type.endsWith("PRIVATE") -> "المساحة الخاصة"
            else -> "ملف إضافي " + profileOrdinal.coerceAtLeast(1)
        }
    }
}
