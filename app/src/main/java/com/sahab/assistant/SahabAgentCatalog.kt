package com.sahab.assistant

/** States distinguish current integrations from work not yet implemented. */
internal object SahabAgentCatalog {
    val capabilities = listOf(
        SahabAgentCapability(SahabAgentId.COORDINATOR, "المنسق المركزي",
            "تصنيف الهدف وتوجيه المهمة إلى الوكيل المختص.", SahabAgentCapability.State.AVAILABLE,
            listOf("SahabBrain", "SahabTaskPlanner", "SahabAgentCoordinator", "SahabAgentRuntimeCore", "SahabAgentWorkflowEngine", "SahabAgentTaskQueueStore", "VoiceInputRouter")),
        SahabAgentCapability(SahabAgentId.DEVICE, "وكيل الهاتف",
            "تنفيذ إجراء Accessibility واحد أو فتح تطبيق مثبت بالاسم بعد موافقة صريحة؛ يتحقق من هوية السياق وظهور التطبيق في المقدمة، ويرفض المطابقة الملتبسة ولا يفتح المتصفح بديلاً.", SahabAgentCapability.State.PARTIAL,
            listOf("SahabDeviceAgent", "VoiceCommandParser", "SahabAccessibilityService", "AccessibilityInteractionController", "AccessibilityActionVerifier", "VoiceTaskActionVerifier")),
        SahabAgentCapability(SahabAgentId.RESEARCH, "وكيل البحث",
            "البحث الموثق وRSS وقراءة صفحات الويب.", SahabAgentCapability.State.PARTIAL,
            listOf("GeminiSearchClient", "DeepSeekSearchClient", "ArticleReader", "RssResearchAgent", "SahabRssResearchAgent", "SahabAgentCoordinator", "VoiceInputRouter", "ResearchEvidenceLedger", "Wikimedia Commons + license gate")),
        SahabAgentCapability(SahabAgentId.VISION, "وكيل الرؤية",
            "فهم الشاشة الأمامية محلياً؛ تحليل الصور العامة قيد التنفيذ، مع فصل الرؤية عن صلاحية اللمس.", SahabAgentCapability.State.PARTIAL,
            listOf("SahabVisionAgent", "AccessibilityScreenSnapshotReader", "ScreenOcrEngine", "ScreenPerceptionFusion", "ScreenOnnxUiClassifier (optional NAV_001 only)", "Android AccessibilityService.takeScreenshot")),
        SahabAgentCapability(SahabAgentId.KNOWLEDGE, "وكيل المعرفة والتعلم",
            "استرجاع المعرفة وإدارة المهارات من نتائج مؤكدة.", SahabAgentCapability.State.PARTIAL,
            listOf("KnowledgeNotebookStore", "SahabKnowledgeAgent local retrieval + approval-gated evidence ingestion", "SahabAgentWorkflowEngine", "SkillLearningPolicy")),
        SahabAgentCapability(SahabAgentId.DOCUMENTS, "وكيل المستندات",
            "قراءة PDF واستخراج النصوص والملخصات.", SahabAgentCapability.State.PARTIAL,
            listOf("KnowledgeNotebookStore", "KnowledgeNotebookPdfVault", "KnowledgeNotebookPdfOcr", "ArabicOcrEngine", "PdfRenderer", "SahabDocumentAgent", "ArticleSummaryGenerator")),
        SahabAgentCapability(SahabAgentId.CONTENT, "وكيل إنتاج المحتوى",
            "بحث موثق وسيناريو ومخطط مشاهد وصوت Android محلي وترجمة SRT وصور معتمدة وتصدير MP4؛ النشر ما زال قيد التنفيذ.", SahabAgentCapability.State.PARTIAL,
            listOf("ResearchEvidenceLedger", "typed upstream evidence handoff", "SahabAgentWorkflowEngine", "SourceGroundedScriptAgent", "SahabContentDraftAgent", "ContentAssetRegistry", "ContentStoryboardBuilder", "SystemVoiceNarrationEngine", "SrtCaptionWriter", "Android TextToSpeech", "LocalContentAssetStore", "Media3 Transformer 1.10.1", "TimedCaptionCanvasOverlay", "MP4 export + FileProvider share", "YouTube Data API pending"))
    )
    fun capability(id: SahabAgentId): SahabAgentCapability? = capabilities.firstOrNull { it.id == id }
}
