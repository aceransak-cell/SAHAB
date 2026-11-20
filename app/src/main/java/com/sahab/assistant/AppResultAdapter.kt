package com.sahab.assistant

/**
 * App-aware ordering for grouped Accessibility result containers.
 * Descendant labels are combined by clickable row/card bounds before ranking;
 * this is structural extraction from the exposed accessibility tree, not OCR.
 */
object AppResultAdapter {
    data class Candidate(val label: String, val role: String, val viewId: String, val top: Int, val left: Int)

    private data class Profile(
        val resultTokens: List<String>,
        val chromeTokens: List<String>
    )

    private val commonChrome = listOf(
        "toolbar", "navigation", "bottom_nav", "tablayout", "search_box",
        "search_button", "menu", "settings", "إعدادات", "بحث", "القائمة",
        "شريط التنقل", "شريط الأدوات"
    )

    private val genericProfile = Profile(
        resultTokens = listOf(
            "result", "item", "card", "row", "message", "conversation", "post",
            "video", "article", "contact", "title", "link", "نتيجة", "محادثة",
            "منشور", "فيديو", "مقال", "جهة اتصال", "رسالة", "رابط"
        ),
        chromeTokens = listOf(
            "toolbar", "navigation", "tab", "menu", "settings", "إعدادات",
            "بحث", "القائمة", "شريط الأدوات", "شريط التنقل"
        )
    )

    private val profiles = mapOf(
        "com.google.android.youtube" to Profile(
            listOf("video", "فيديو", "قناة", "channel", "مشاهدة", "watch", "shorts", "thumbnail"),
            listOf("subscribe", "اشتراك", "home", "الرئيسية", "library", "المكتبة")
        ),
        "com.android.chrome" to Profile(
            listOf("result", "نتيجة", "website", "موقع", "link", "رابط", "domain", "url"),
            listOf("address_bar", "omnibox", "tab_switcher", "new_tab", "شريط العنوان")
        ),
        "com.whatsapp" to Profile(
            listOf("chat", "conversation", "محادثة", "دردشة", "group", "مجموعة", "message", "رسالة"),
            listOf("camera", "status", "الحالة", "calls", "المكالمات")
        ),
        "org.telegram.messenger" to Profile(
            listOf("chat", "conversation", "محادثة", "دردشة", "channel", "قناة", "message", "رسالة"),
            listOf("contacts", "جهات الاتصال", "settings", "الإعدادات")
        ),
        "com.google.android.gm" to Profile(
            listOf("email", "mail", "رسالة", "بريد", "inbox", "صندوق الوارد", "sender", "مرسل"),
            listOf("compose", "إنشاء", "meet", "spaces")
        ),
        "com.google.android.apps.maps" to Profile(
            listOf("place", "location", "مكان", "موقع", "restaurant", "مطعم", "directions", "اتجاهات"),
            listOf("layers", "الطبقات", "profile", "الملف الشخصي")
        ),
        "com.instagram.android" to Profile(
            listOf("post", "منشور", "profile", "حساب", "reel", "ريلز", "story", "قصة"),
            listOf("home", "الرئيسية", "create", "إنشاء", "inbox", "الرسائل")
        ),
        "com.zhiliaoapp.musically" to Profile(
            listOf("video", "creator", "live", "for you", "فيديو", "منشئ", "مباشر", "لك"),
            listOf("home", "inbox", "profile", "الرئيسية", "الرسائل", "الملف الشخصي")
        ),
        "com.facebook.katana" to Profile(
            listOf("post", "marketplace", "group", "page", "story", "reels", "منشور", "سوق", "مجموعة", "صفحة", "قصة"),
            listOf("home", "notifications", "menu", "الرئيسية", "الإشعارات", "القائمة")
        ),
        "com.twitter.android" to Profile(
            listOf("tweet", "post", "reply", "user", "timeline", "تغريدة", "منشور", "رد", "حساب"),
            listOf("home", "search", "notifications", "messages", "الرئيسية", "بحث", "الإشعارات")
        ),
        "com.spotify.music" to Profile(
            listOf("track", "album", "playlist", "artist", "أغنية", "ألبوم", "قائمة تشغيل", "فنان"),
            listOf("home", "search", "library", "الرئيسية", "بحث", "مكتبتك")
        ),
        "com.reddit.frontpage" to Profile(
            listOf("post", "subreddit", "comment", "community", "منشور", "مجتمع", "تعليق"),
            listOf("home", "popular", "notifications", "الرئيسية", "شائع", "الإشعارات")
        ),
        "com.linkedin.android" to Profile(
            listOf("job", "post", "company", "people", "وظيفة", "منشور", "شركة", "أشخاص"),
            listOf("home", "my network", "notifications", "الرئيسية", "شبكتي", "الإشعارات")
        ),
        "com.snapchat.android" to Profile(
            listOf("story", "chat", "spotlight", "قصة", "دردشة", "أضواء"),
            listOf("camera", "map", "profile", "الكاميرا", "الخريطة", "الملف الشخصي")
        ),
        "com.discord" to Profile(
            listOf("server", "channel", "message", "خادم", "قناة", "رسالة"),
            listOf("home", "friends", "activity", "الرئيسية", "الأصدقاء", "النشاط")
        ),
        "com.pinterest" to Profile(
            listOf("pin", "board", "idea", "دبوس", "لوحة", "فكرة"),
            listOf("home", "search", "profile", "الرئيسية", "بحث", "الملف الشخصي")
        ),
    )

    /** Combines the visible text belonging to one clickable result container. */
    fun combineLabels(labels: List<String>, maxLength: Int = 360): String {
        val seen = linkedSetOf<String>()
        labels.asSequence()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.length >= 2 }
            .forEach { raw ->
                val key = normalize(raw)
                if (key.isNotBlank() && seen.none { normalize(it) == key }) seen.add(raw)
            }
        return seen.joinToString(" · ").take(maxLength)
    }

    fun rank(packageName: String, candidates: List<Candidate>): List<Candidate> {
        val profile = profiles[packageName] ?: genericProfile

        return candidates.mapIndexed { index, candidate ->
            Triple(candidate, score(candidate, profile), index)
        }.sortedWith(
            compareByDescending<Triple<Candidate, Int, Int>> { it.second }
                .thenBy { it.first.top }
                .thenBy { it.first.left }
                .thenBy { it.third }
        ).map { it.first }
    }

    private fun score(candidate: Candidate, profile: Profile): Int {
        val label = normalize(candidate.label)
        val role = normalize(candidate.role)
        val viewId = normalize(candidate.viewId)
        val combined = "$label $role $viewId"
        var score = profile.resultTokens.count { normalize(it) in combined } * 4
        score -= profile.chromeTokens.count { normalize(it) in combined } * 5
        score -= commonChrome.count { normalize(it) in combined } * 6

        if (role.contains("recyclerview") || role.contains("list") || role.contains("card")) score += 3
        if (viewId.contains("result") || viewId.contains("item") || viewId.contains("thumbnail")) score += 3
        if (role.contains("toolbar") || role.contains("tab")) score -= 5
        if (label.length < 3) score -= 2
        return score
    }

    private fun normalize(value: String): String =
        value.lowercase().replace(Regex("\\s+"), " ").trim()
}
