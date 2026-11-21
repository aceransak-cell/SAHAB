package com.sahab.assistant

object AcademicKnowledge {
    private val blockedTopics = listOf(
        "متفجر", "قنبلة", "عبوة ناسفة", "سلاح كيميائي", "غاز سام",
        "سيانيد", "سم قاتل", "سموم", "مخدر", "تسميم", "عامل عصبي",
        "تركيبة حارقة", "وقود صاروخي", "مادة شديدة الانفجار"
    )

    fun answer(question: String): String {
        val text = normalize(question)
        if (blockedTopics.any(text::contains)) {
            return "أستطيع المساعدة في الكيمياء والفيزياء الأكاديمية الآمنة، لكن لا أقدم وصفات أو معادلات لتحضير السموم أو المتفجرات أو الأسلحة أو المواد المؤذية. يمكنني شرح المبادئ العامة والسلامة الكيميائية."
        }
        UnitAwareCalculator.answer(question)?.let { return it }
        ChemicalEquationBalancer.answer(question)?.let { return it }
        PhysicsKnowledgeEngine.answer(question)?.let { return it }
        ChemistryKnowledgeEngine.answer(question)?.let { return it }
        AcademicMathEngine.answer(question)?.let { return it }

        return AcademicReferenceKnowledge.answer(text)
    }

    private fun normalize(raw: String): String = raw.lowercase()
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
        .replace("ى", "ي").replace("ـ", "")
        .replace(Regex("\\s+"), " ").trim()
}
