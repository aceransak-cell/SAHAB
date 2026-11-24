package com.sahab.assistant

/** Resolves explicit Arabic or English requests for the five premium visual identities. */
internal object SahabHologramStyleCommand {
    fun parse(raw: String): SahabHologramView.Design? {
        val text=ArabicTextNormalizer.forMatching(raw)
        if(text.isBlank()) return null
        val aliases=listOf("nebula bloom","quantum lattice","silk vortex","obsidian echo","aurora prism")
        val intent=listOf("غير التصميم","بدل التصميم","غير الستايل","بدل الستايل","غير شكل","بدل شكل","اجعل التصميم","اجعل الستايل","اختر تصميم","اختار تصميم","استخدم تصميم","استعمل تصميم","اعرض تصميم","اعرض الستايل","خلي التصميم","خل التصميم","switch design","switch to ","change design","use theme","set theme").any(text::contains) || text.startsWith("use ")
        val exact=SahabHologramView.Design.values().any { val n=ArabicTextNormalizer.forMatching(it.spokenName); text==n || text=="تصميم "+n || text=="ستايل "+n } || aliases.any { text==it }
        if(!intent && !exact) return null
        return when {
            listOf("زهرة السديم","زهره السديم","السديم","nebula","bloom").any(text::contains) -> SahabHologramView.Design.NEBULA
            listOf("الشبكة الكمية","الشبكه الكميه","الشبكة","كمي","quantum","lattice").any(text::contains) -> SahabHologramView.Design.QUANTUM
            listOf("الدوامة الحريرية","الدوامه الحريريه","الحرير","silk","vortex").any(text::contains) -> SahabHologramView.Design.SILK
            listOf("صدى السبج","صدي السبج","السبج","obsidian","echo").any(text::contains) -> SahabHologramView.Design.OBSIDIAN
            listOf("منشور الشفق","منشور","الشفق","aurora","prism").any(text::contains) -> SahabHologramView.Design.AURORA
            else -> null
        }
    }
    fun direction(raw: String): Int? {
        val text=ArabicTextNormalizer.forMatching(raw)
        val nextAliases = setOf(
            "غير الستايل", "بدل الستايل", "غير الواجهة", "بدل الواجهة",
            "غير التصميم", "بدل التصميم", "غير شكل سحاب", "بدل شكل سحاب",
            "change style", "change interface"
        )
        val previousAliases = setOf("ارجع للتصميم السابق", "الستايل السابق", "الواجهة السابقة")
        return when {
            text in nextAliases || listOf("التصميم التالي","التصميم اللي بعده","التصميم القادم","التالي","next design").any(text::contains) -> 1
            text in previousAliases || listOf("التصميم السابق","التصميم اللي قبله","السابق","previous design").any(text::contains) -> -1
            else -> null
        }
    }
}
