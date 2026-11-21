package com.sahab.assistant

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Safe chemistry concepts and molar-mass calculations for common formulae. */
object ChemistryKnowledgeEngine {
    private val atomicMasses = mapOf(
        "H" to 1.008, "C" to 12.011, "N" to 14.007, "O" to 15.999,
        "F" to 18.998, "Na" to 22.990, "Mg" to 24.305, "Al" to 26.982,
        "Si" to 28.085, "P" to 30.974, "S" to 32.06, "Cl" to 35.45,
        "K" to 39.098, "Ca" to 40.078, "Fe" to 55.845, "Cu" to 63.546,
        "Zn" to 65.38, "Br" to 79.904, "Ag" to 107.868, "I" to 126.904,
        "Ba" to 137.327
    )

    fun answer(question: String): String? {
        val text = normalize(question)
        val formulaMatch = Regex("""(?:الكتلة المولية|احسب الكتلة المولية|molar mass)\\s*(?:ل|لـ|of)?\\s*([A-Z][A-Za-z0-9()]*)""")
            .find(question)
        if (formulaMatch != null) {
            val formula = formulaMatch.groupValues[1]
            val mass = FormulaMassParser(formula).parse() ?: return "لم أتمكن من قراءة الصيغة الكيميائية ${formula} بثقة. تحقق من كتابة رموز العناصر والأرقام."
            return "الكتلة المولية للصيغة $formula تساوي ${format(mass)} غ/مول، وفق الكتل الذرية القياسية التقريبية."
        }

        return when {
            containsAny(text, "ما هو المول", "ما هو mole", "المول") ->
                "المول وحدة كمية المادة في النظام الدولي، ويحتوي على 6.02214076×10²³ كياناً أساسياً. العلاقة: n = m/M، حيث n كمية المادة بالمول وm الكتلة بالغرام وM الكتلة المولية غ/مول."
            containsAny(text, "التركيز المولاري", "المولارية") ->
                "التركيز المولاري C يساوي كمية المذاب بالمول مقسومة على حجم المحلول باللتر: C = n/V، ووحدته mol/L."
            containsAny(text, "الرقم الهيدروجيني", "الاس الهيدروجيني", "ph") ->
                "الرقم الهيدروجيني pH مقياس لوغاريتمي مرتبط بنشاط أيونات الهيدروجين: pH = −log₁₀(aH⁺). في المحاليل المائية المخففة عند 25°C، القيمة الأقل من 7 حمضية والأعلى من 7 قاعدية."
            containsAny(text, "الرابطة الايونية", "الرابطة الأيونية") ->
                "الرابطة الأيونية تنشأ من التجاذب الكهروستاتيكي بين أيونات موجبة وسالبة، وغالباً تنتج عن انتقال إلكترونات من ذرة إلى أخرى."
            containsAny(text, "الرابطة التساهمية") ->
                "الرابطة التساهمية تنتج من مشاركة ذرتين زوجاً أو أكثر من الإلكترونات. قد تكون المشاركة متساوية أو قطبية بحسب فرق السالبية الكهربائية."
            containsAny(text, "التاكسد", "الأكسدة والاختزال", "الاختزال") ->
                "الأكسدة هي فقد الإلكترونات وارتفاع عدد التأكسد، والاختزال هو اكتساب الإلكترونات وانخفاض عدد التأكسد. تحدث العمليتان معاً في تفاعل الأكسدة والاختزال."
            containsAny(text, "الجدول الدوري") ->
                "يرتب الجدول الدوري العناصر حسب العدد الذري تصاعدياً. تتكرر خواص العناصر دورياً بسبب انتظام التوزيع الإلكتروني، وتضم الأعمدة مجموعات ذات خواص متشابهة."
            containsAny(text, "الحامض", "الحمض والقاعدة", "القواعد") ->
                "وفق تعريف برونستد-لوري، الحمض مانح للبروتون H⁺ والقاعدة مستقبلة له. قوة الحمض والقاعدة تعتمد على مدى التأين أو انتقال البروتون في الوسط."
            else -> null
        }
    }

    private fun containsAny(text: String, vararg terms: String) = terms.any { normalize(it) in text }

    private fun normalize(raw: String): String = raw.lowercase()
        .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
        .replace(Regex("[\\\\u064B-\\\\u065F\\\\u0670]"), "")
        .replace(Regex("\\\\s+"), " ").trim()

    private fun format(value: Double): String =
        DecimalFormat("0.###", DecimalFormatSymbols(Locale.US)).format(value)

    private class FormulaMassParser(private val source: String) {
        private var index = 0

        fun parse(): Double? = try {
            require(source.isNotBlank() && source.length <= 40)
            val total = group(false)
            require(index == source.length && total > 0.0)
            total
        } catch (_: IllegalArgumentException) {
            null
        }

        private fun group(nested: Boolean): Double {
            var sum = 0.0
            var found = false
            while (index < source.length && source[index] != ')') {
                val atomMass = if (source[index] == '(') {
                    index++
                    val inner = group(true)
                    require(index < source.length && source[index] == ')')
                    index++
                    inner
                } else {
                    val start = index++
                    if (index < source.length && source[index].isLowerCase()) index++
                    val symbol = source.substring(start, index)
                    atomicMasses[symbol] ?: throw IllegalArgumentException("Unknown element")
                }
                val count = readCount()
                sum += atomMass * count
                found = true
                require(sum.isFinite() && sum <= 1.0e7)
            }
            require(found)
            if (!nested) require(index == source.length || source[index] != ')')
            return sum
        }

        private fun readCount(): Int {
            val start = index
            while (index < source.length && source[index].isDigit()) index++
            if (start == index) return 1
            val count = source.substring(start, index).toIntOrNull() ?: throw IllegalArgumentException("Bad count")
            require(count in 1..1000)
            return count
        }
    }
}
