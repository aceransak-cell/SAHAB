package com.sahab.assistant

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Deterministic physics explanations and dimension-aware introductory calculations. */
object PhysicsKnowledgeEngine {
    private val number = "([+-]?\\d+(?:\\.\\d+)?)"

    fun answer(question: String): String? {
        val text = normalize(question)
        val values = Regex(number).findAll(text).mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()

        if (containsAny(text, "احسب القوة", "القوة تساوي", "قانون نيوتن الثاني") && values.size >= 2) {
            val mass = values[0]
            val acceleration = values[1]
            if (mass >= 0.0 && acceleration >= 0.0) {
                return "القوة = الكتلة × التسارع = ${format(mass)} × ${format(acceleration)} = ${format(mass * acceleration)} نيوتن."
            }
        }
        if (containsAny(text, "احسب الطاقة الحركية", "الطاقة الحركية") && values.size >= 2) {
            val mass = values[0]
            val speed = values[1]
            if (mass >= 0.0) return "الطاقة الحركية = ½ × الكتلة × مربع السرعة = ${format(0.5 * mass * speed * speed)} جول."
        }
        if (containsAny(text, "احسب الكثافة", "احسب كثافة") && values.size >= 2) {
            val mass = values[0]
            val volume = values[1]
            if (mass >= 0.0 && volume > 0.0) return "الكثافة = الكتلة ÷ الحجم = ${format(mass / volume)}. تأكد من توحيد وحدتي الكتلة والحجم."
            if (volume == 0.0) return "لا يمكن حساب الكثافة عندما يكون الحجم صفراً."
        }
        if (containsAny(text, "احسب الشغل", "الشغل يساوي") && values.size >= 2) {
            return "الشغل = القوة × الإزاحة (عندما تكون القوة في اتجاه الحركة) = ${format(values[0] * values[1])} جول."
        }
        if (containsAny(text, "احسب القدرة", "القدرة تساوي") && values.size >= 2) {
            if (values[1] <= 0.0) return "الزمن يجب أن يكون أكبر من صفر لحساب القدرة."
            return "القدرة = الشغل ÷ الزمن = ${format(values[0] / values[1])} واط."
        }
        if (containsAny(text, "احسب الزخم", "كمية الحركة") && values.size >= 2) {
            return "الزخم = الكتلة × السرعة = ${format(values[0] * values[1])} كغ·م/ث."
        }
        if (containsAny(text, "احسب الجهد", "فرق الجهد") && values.size >= 2) {
            return "وفق قانون أوم: الجهد = التيار × المقاومة = ${format(values[0] * values[1])} فولت."
        }
        if (containsAny(text, "احسب التيار") && values.size >= 2) {
            if (values[1] == 0.0) return "لا يمكن حساب التيار عندما تكون المقاومة صفراً."
            return "وفق قانون أوم: التيار = الجهد ÷ المقاومة = ${format(values[0] / values[1])} أمبير."
        }
        if (containsAny(text, "احسب المقاومة") && values.size >= 2) {
            if (values[1] == 0.0) return "لا يمكن القسمة على تيار يساوي صفراً لحساب المقاومة."
            return "وفق قانون أوم: المقاومة = الجهد ÷ التيار = ${format(values[0] / values[1])} أوم."
        }
        if (containsAny(text, "احسب السرعة المتوسطة") && values.size >= 2) {
            if (values[1] <= 0.0) return "الزمن يجب أن يكون أكبر من صفر لحساب السرعة المتوسطة."
            return "السرعة المتوسطة = المسافة ÷ الزمن = ${format(values[0] / values[1])} وحدة مسافة لكل وحدة زمن."
        }

        return when {
            containsAny(text, "قانون نيوتن الاول", "قانون نيوتن الأول", "القصور الذاتي") ->
                "قانون نيوتن الأول: يبقى الجسم ساكناً أو متحركاً بسرعة ثابتة في خط مستقيم ما لم تؤثر فيه محصلة قوة خارجية. يسمى ذلك القصور الذاتي."
            containsAny(text, "قانون نيوتن الثاني", "القوة والتسارع") ->
                "قانون نيوتن الثاني: محصلة القوة تساوي الكتلة مضروبة في التسارع: F = m × a. وحدة القوة نيوتن (N)."
            containsAny(text, "قانون نيوتن الثالث", "الفعل ورد الفعل") ->
                "قانون نيوتن الثالث: لكل فعل رد فعل مساوٍ له في المقدار ومعاكس له في الاتجاه، وتؤثر القوتان في جسمين مختلفين."
            containsAny(text, "الجاذبية", "تسارع الجاذبية") ->
                "قرب سطح الأرض يبلغ تسارع الجاذبية تقريباً 9.81 م/ث²، وقد تتغير قيمته قليلاً باختلاف الموقع والارتفاع."
            containsAny(text, "الطاقة الحركية") ->
                "الطاقة الحركية هي طاقة الحركة: Eₖ = ½mv²، حيث m الكتلة بالكيلوغرام وv السرعة بالمتر لكل ثانية، والناتج بالجول."
            containsAny(text, "طاقة الوضع", "الطاقة الكامنة") ->
                "طاقة وضع الجاذبية قرب سطح الأرض: Eₚ = mgh، حيث m الكتلة وg تسارع الجاذبية وh الارتفاع."
            containsAny(text, "قانون اوم", "قانون أوم", "المقاومة والجهد") ->
                "قانون أوم: فرق الجهد V يساوي شدة التيار I مضروبة في المقاومة R: V = IR، بشرط انطباق السلوك الأومي على العنصر."
            containsAny(text, "الضغط") ->
                "الضغط يساوي القوة العمودية مقسومة على المساحة: P = F/A، ووحدته الباسكال (Pa)."
            containsAny(text, "السرعة المتوسطة") ->
                "السرعة المتوسطة = المسافة الكلية ÷ الزمن الكلي. لا تخلط بينها وبين السرعة المتجهة التي تتضمن الاتجاه."
            else -> null
        }
    }

    private fun containsAny(text: String, vararg terms: String) = terms.any { normalize(it) in text }

    private fun normalize(raw: String): String = raw.lowercase()
        .map { ch -> when (ch) {
            in '٠'..'٩' -> ('0'.code + ch.code - '٠'.code).toChar()
            in '۰'..'۹' -> ('0'.code + ch.code - '۰'.code).toChar()
            '٫' -> '.'
            else -> ch
        } }.joinToString("")
        .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace(Regex("\\s+"), " ").trim()

    private fun format(value: Double): String =
        DecimalFormat("0.####", DecimalFormatSymbols(Locale.US)).format(value)
}
