package com.sahab.assistant

/** Orders visible clickable candidates with app-specific vocabulary and Accessibility metadata. */
object AppResultAdapter {
    data class Candidate(val label: String, val role: String, val viewId: String, val top: Int, val left: Int)
    private data class Profile(val tokens: List<String>)
    private val profiles = mapOf(
        "com.google.android.youtube" to Profile(listOf("video", "فيديو", "قناة", "channel", "مشاهدة", "watch", "shorts", "thumbnail")),
        "com.android.chrome" to Profile(listOf("result", "نتيجة", "website", "موقع", "link", "رابط", "search", "بحث", "url")),
        "com.whatsapp" to Profile(listOf("chat", "conversation", "محادثة", "دردشة", "group", "مجموعة", "message", "رسالة")),
        "org.telegram.messenger" to Profile(listOf("chat", "conversation", "محادثة", "دردشة", "channel", "قناة", "message", "رسالة")),
        "com.google.android.gm" to Profile(listOf("email", "mail", "رسالة", "بريد", "inbox", "صندوق الوارد", "sender", "مرسل")),
        "com.google.android.apps.maps" to Profile(listOf("place", "location", "مكان", "موقع", "restaurant", "مطعم", "directions", "اتجاهات")),
        "com.instagram.android" to Profile(listOf("post", "منشور", "profile", "حساب", "reel", "ريلز", "story", "قصة"))
    )
    fun rank(packageName: String, candidates: List<Candidate>): List<Candidate> {
        val profile = profiles[packageName] ?: return candidates.sortedWith(compareBy<Candidate> { it.top }.thenBy { it.left })
        return candidates.mapIndexed { index, candidate ->
            val text = (candidate.label + " " + candidate.role + " " + candidate.viewId).lowercase()
            Triple(candidate, profile.tokens.count(text::contains), index)
        }.sortedWith(compareByDescending<Triple<Candidate, Int, Int>> { it.second }
            .thenBy { it.first.top }.thenBy { it.first.left }.thenBy { it.third }).map { it.first }
    }
}
