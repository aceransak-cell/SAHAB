package com.sahab.assistant

/** Deterministic routing only; no network or Accessibility side effects are performed here. */
internal object SahabAgentOrchestrator {
    data class Route(
        val specialist: SahabAgentId,
        val taskKind: SahabAgentTaskKind,
        val requiresFreshContext: Boolean,
        val requiresUserApproval: Boolean
    )

    fun route(task: SahabAgentTask): Route? {
        val specialist = when (task.kind) {
            SahabAgentTaskKind.DEVICE_TASK -> SahabAgentId.DEVICE
            SahabAgentTaskKind.WEB_RESEARCH -> SahabAgentId.RESEARCH
            SahabAgentTaskKind.IMAGE_UNDERSTANDING, SahabAgentTaskKind.SCREEN_UNDERSTANDING -> SahabAgentId.VISION
            SahabAgentTaskKind.KNOWLEDGE_RETRIEVAL -> SahabAgentId.KNOWLEDGE
            SahabAgentTaskKind.DOCUMENT_READING -> SahabAgentId.DOCUMENTS
            SahabAgentTaskKind.CONTENT_PRODUCTION -> SahabAgentId.CONTENT
            SahabAgentTaskKind.UNKNOWN -> return null
        }
        return Route(specialist, task.kind,
            task.kind == SahabAgentTaskKind.DEVICE_TASK || task.kind == SahabAgentTaskKind.SCREEN_UNDERSTANDING,
            task.kind == SahabAgentTaskKind.DEVICE_TASK ||
                task.kind == SahabAgentTaskKind.CONTENT_PRODUCTION ||
                (task.kind == SahabAgentTaskKind.KNOWLEDGE_RETRIEVAL && task.upstreamEvidence.isNotEmpty()))
    }

    fun classify(request: String): SahabAgentTaskKind {
        val text = ArabicTextNormalizer.forMatching(request)
        if (text.isBlank()) return SahabAgentTaskKind.UNKNOWN
        return when {
            listOf("فيديو", "يوتيوب", "سيناريو", "اصنع محتوى", "انشئ محتوى", "video", "youtube", "create content").any(text::contains) -> SahabAgentTaskKind.CONTENT_PRODUCTION
            listOf("حلل الشاشة", "اقرأ الشاشة", "اقرا الشاشة", "افهم الشاشة", "ماذا يظهر على الشاشة", "ما الذي يظهر على الشاشة", "read screen", "analyze screen", "current screen").any(text::contains) || text == "screen" -> SahabAgentTaskKind.SCREEN_UNDERSTANDING
            listOf("صورة", "صور", "حلل الصورة", "ماذا في الصورة").any(text::contains) -> SahabAgentTaskKind.IMAGE_UNDERSTANDING
            listOf("pdf", "ملف", "مستند", "اقرا الملف", "اقرأ الملف").any(text::contains) -> SahabAgentTaskKind.DOCUMENT_READING
            listOf("دفتر المعرفة", "معلومة محفوظة", "ذاكرتك", "المعرفة المحلية", "احفظ في دفتر", "save to knowledge", "store in notebook").any(text::contains) -> SahabAgentTaskKind.KNOWLEDGE_RETRIEVAL
            listOf("ابحث", "بحث", "مصادر", "مواقع", "على الانترنت", "على الإنترنت", "search", "look up", "find sources", "research").any(text::contains) -> SahabAgentTaskKind.WEB_RESEARCH
            listOf("افتح", "اضغط", "انقر", "انتقل", "اكتب", "شغل التطبيق", "اسحب", "مرر", "تمرير", "ضغط مطول", "اضغط مطول", "ارجع", "رجوع", "الشاشة الرئيسية", "التطبيقات الأخيرة", "التطبيقات الاخيرة", "open", "launch", "tap", "click", "navigate", "type", "drag", "scroll", "swipe", "long press", "back", "home", "recent apps").any(text::contains) -> SahabAgentTaskKind.DEVICE_TASK
            else -> SahabAgentTaskKind.UNKNOWN
        }
    }

    fun createTask(request: String): SahabAgentTask =
        SahabAgentTask(classify(request), request.trim().take(2_000))
}
