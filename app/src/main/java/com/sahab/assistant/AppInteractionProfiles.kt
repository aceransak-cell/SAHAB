package com.sahab.assistant

/**
 * Small offline UI vocabulary profiles for common Android apps.
 * These are hints, not assumptions that every app version exposes the same controls.
 */
object AppInteractionProfiles {
    fun searchLabels(packageName: String): List<String> {
        val common = listOf("بحث", "Search", "ابحث", "البحث")
        return when (packageName) {
            "com.google.android.youtube" -> listOf("بحث", "Search", "بحث YouTube", "Search YouTube", "ابحث")
            "com.whatsapp" -> listOf("بحث", "Search", "بحث في المحادثات", "Search chats", "البحث")
            "org.telegram.messenger" -> listOf("بحث", "Search", "البحث", "Search messages")
            "com.instagram.android" -> listOf("بحث", "Search", "استكشاف", "Explore")
            "com.google.android.gm" -> listOf("بحث في البريد", "Search in mail", "بحث", "Search")
            "com.android.chrome" -> listOf("بحث أو اكتب عنوان الويب", "Search or type web address", "بحث", "Search")
            "com.google.android.apps.maps" -> listOf("البحث هنا", "Search here", "ابحث هنا", "Search")
            "com.facebook.katana" -> listOf("بحث", "Search", "ابحث")
            "com.twitter.android" -> listOf("بحث", "Search", "استكشف", "Explore")
            "com.zhiliaoapp.musically" -> listOf("بحث", "Search")
            "com.spotify.music" -> listOf("بحث", "Search", "Find")
            "com.reddit.frontpage" -> listOf("بحث", "Search", "ابحث")
            "com.linkedin.android" -> listOf("بحث", "Search", "وظائف", "Jobs")
            "com.discord" -> listOf("بحث", "Search", "البحث في الخادم")
            else -> common
        }
    }

    fun resultContainerHints(packageName: String): List<String> = when (packageName) {
        "com.whatsapp" -> listOf("chat", "conversation", "محادثة")
        "org.telegram.messenger" -> listOf("message", "chat", "رسالة", "محادثة")
        "com.google.android.youtube" -> listOf("video", "result", "فيديو", "نتيجة")
        "com.instagram.android" -> listOf("post", "account", "منشور", "حساب")
        "com.zhiliaoapp.musically" -> listOf("video", "creator", "فيديو", "منشئ")
        "com.facebook.katana" -> listOf("post", "group", "page", "منشور", "مجموعة", "صفحة")
        "com.twitter.android" -> listOf("tweet", "post", "user", "تغريدة", "منشور", "حساب")
        "com.spotify.music" -> listOf("track", "album", "playlist", "أغنية", "ألبوم")
        "com.reddit.frontpage" -> listOf("post", "subreddit", "comment", "منشور", "مجتمع", "تعليق")
        "com.linkedin.android" -> listOf("job", "company", "post", "وظيفة", "شركة", "منشور")
        else -> emptyList()
    }
}
