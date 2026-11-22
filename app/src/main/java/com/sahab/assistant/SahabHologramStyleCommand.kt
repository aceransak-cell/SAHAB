package com.sahab.assistant

/** Parses explicit Arabic voice requests for one of Sahab's five visual identities. */
internal object SahabHologramStyleCommand {
    fun parse(raw: String): SahabHologramView.Design? {
        val text = ArabicTextNormalizer.forMatching(raw)
        if (text.isBlank()) return null

        val hasStyleIntent = listOf(
            "غير التصميم", "بدل التصميم", "غير الستايل", "بدل الستايل",
            "غير شكل", "بدل شكل", "اجعل التصميم", "اجعل الستايل",
            "اختر تصميم", "اختار تصميم", "استخدم تصميم", "استعمل تصميم",
            "اعرض تصميم", "اعرض الستايل", "خلي التصميم", "خل التصميم"
        ).any(text::contains)

        val isExactStyleName = SahabHologramView.Design.values().any { design ->
            val name = ArabicTextNormalizer.forMatching(design.spokenName)
            text == name || text == "تصميم $name" || text == "ستايل $name"
        }
        if (!hasStyleIntent && !isExactStyleName) return null

        return when {
            listOf("الماسه", "ماسه", "الماسة", "هولوغرافيه", "هولوغرافية", "diamond")
                .any(text::contains) -> SahabHologramView.Design.DIAMOND
            listOf("العين الرقميه", "العين الرقمية", "تصميم العين", "ستايل العين", "عين رقميه")
                .any(text::contains) -> SahabHologramView.Design.EYE
            listOf("البلازما", "السائله", "السائلة", "liquid")
                .any(text::contains) -> SahabHologramView.Design.PLASMA
            listOf("الموجه العصبيه", "الموجة العصبية", "الموجه", "الموجة", "neural")
                .any(text::contains) -> SahabHologramView.Design.NEURAL
            listOf("البلوريه", "البلورية", "البلوره", "البلورة", "الكريستال", "crystal")
                .any(text::contains) -> SahabHologramView.Design.CRYSTAL
            else -> null
        }
    }
}
