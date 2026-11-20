package com.sahab.assistant

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object UnitAwareCalculator {
    private data class UnitDef(
        val id: String,
        val dimension: String,
        val symbol: String,
        val factor: Double,
        val offset: Double = 0.0,
        val aliases: List<String>
    )

    private val units = listOf(
        UnitDef("m", "length", "م", 1.0, aliases = listOf("متر", "امتار", "meter", "meters", "m")),
        UnitDef("km", "length", "كم", 1000.0, aliases = listOf("كيلومتر", "كيلو متر", "كم", "km", "kilometer", "kilometers")),
        UnitDef("cm", "length", "سم", 0.01, aliases = listOf("سنتيمتر", "سم", "cm", "centimeter", "centimeters")),
        UnitDef("mm", "length", "مم", 0.001, aliases = listOf("مليمتر", "ملليمتر", "مم", "mm", "millimeter")),
        UnitDef("in", "length", "بوصة", 0.0254, aliases = listOf("بوصة", "انش", "inch", "inches", "in")),
        UnitDef("ft", "length", "قدم", 0.3048, aliases = listOf("قدم", "اقدام", "foot", "feet", "ft")),
        UnitDef("mi", "length", "ميل", 1609.344, aliases = listOf("ميل", "اميال", "mile", "miles", "mi")),
        UnitDef("kg", "mass", "كغ", 1.0, aliases = listOf("كيلوغرام", "كيلوجرام", "كجم", "كغ", "kg", "kilogram")),
        UnitDef("g", "mass", "غ", 0.001, aliases = listOf("غرام", "جرام", "غ", "جم", "g", "gram")),
        UnitDef("mg", "mass", "ملغ", 0.000001, aliases = listOf("مليغرام", "ملليغرام", "ملغم", "ملغ", "mg")),
        UnitDef("lb", "mass", "رطل", 0.45359237, aliases = listOf("رطل", "باوند", "pound", "pounds", "lb")),
        UnitDef("L", "volume", "لتر", 0.001, aliases = listOf("لتر", "لترات", "liter", "litre", "l")),
        UnitDef("mL", "volume", "مل", 0.000001, aliases = listOf("ملليلتر", "مليلتر", "مل", "ml", "milliliter")),
        UnitDef("m3", "volume", "م³", 1.0, aliases = listOf("متر مكعب", "مكعب متر", "m3", "م٣")),
        UnitDef("s", "time", "ث", 1.0, aliases = listOf("ثانية", "ثواني", "ث", "second", "seconds", "sec", "s")),
        UnitDef("min", "time", "دقيقة", 60.0, aliases = listOf("دقيقة", "دقائق", "min", "minute", "minutes")),
        UnitDef("h", "time", "ساعة", 3600.0, aliases = listOf("ساعة", "ساعات", "hour", "hours", "hr", "h")),
        UnitDef("day", "time", "يوم", 86400.0, aliases = listOf("يوم", "ايام", "day", "days")),
        UnitDef("mps", "speed", "م/ث", 1.0, aliases = listOf("متر في الثانية", "متر لكل ثانية", "متر ثانية", "m/s", "mps")),
        UnitDef("kmh", "speed", "كم/س", 1.0 / 3.6, aliases = listOf("كيلومتر في الساعة", "كم في الساعة", "كم ساعة", "كم/س", "km/h", "kmh")),
        UnitDef("mph", "speed", "ميل/س", 0.44704, aliases = listOf("ميل في الساعة", "ميل ساعة", "mph")),
        UnitDef("C", "temperature", "°م", 1.0, 273.15, listOf("درجة مئوية", "مئوية", "سيليزية", "celsius", "c", "°c")),
        UnitDef("F", "temperature", "°ف", 5.0 / 9.0, 255.3722222222222, listOf("فهرنهايت", "fahrenheit", "f", "°f")),
        UnitDef("K", "temperature", "كلفن", 1.0, 0.0, listOf("كلفن", "kelvin", "k")),
        UnitDef("Pa", "pressure", "باسكال", 1.0, aliases = listOf("باسكال", "pa", "pascal")),
        UnitDef("kPa", "pressure", "كيلوباسكال", 1000.0, aliases = listOf("كيلوباسكال", "kpa")),
        UnitDef("bar", "pressure", "بار", 100000.0, aliases = listOf("بار", "bar")),
        UnitDef("atm", "pressure", "ضغط جوي", 101325.0, aliases = listOf("ضغط جوي", "atm", "atmosphere")),
        UnitDef("J", "energy", "جول", 1.0, aliases = listOf("جول", "j", "joule")),
        UnitDef("kJ", "energy", "كيلوجول", 1000.0, aliases = listOf("كيلوجول", "kj")),
        UnitDef("cal", "energy", "cal", 4.184, aliases = listOf("سعرة صغيرة", "cal")),
        UnitDef("kcal", "energy", "كيلو سعرة", 4184.0, aliases = listOf("كيلو سعرة", "كيلوكالوري", "kcal")),
        UnitDef("kWh", "energy", "كيلوواط ساعة", 3600000.0, aliases = listOf("كيلوواط ساعة", "كيلووات ساعة", "kwh"))
    )

    private val aliases = units.flatMap { unit ->
        (unit.aliases + unit.id + unit.symbol).map { normalizeUnit(it) to unit }
    }.toMap()

    fun answer(question: String): String? {
        val text = normalizeText(question)
        if (!listOf("حول", "تحويل", "كم يساوي").any(text::contains)) return null
        val number = """([+-]?\d+(?:\.\d+)?)"""
        val pattern = Regex("""(?:حول(?:\s+لي)?|تحويل|كم يساوي)\s*$number\s*(.+?)\s+(?:الى|إلى|لـ|بال|ب)\s*(.+)$""")
        val match = pattern.find(text) ?: return null
        val value = match.groupValues[1].toDoubleOrNull() ?: return null
        val from = resolveUnit(match.groupValues[2]) ?: return null
        val to = resolveUnit(match.groupValues[3]) ?: return null
        if (from.dimension != to.dimension) {
            return "لا يمكن التحويل مباشرة بين " + from.symbol + " و" + to.symbol + " لأنهما من بُعدين مختلفين."
        }
        val baseValue = value * from.factor + from.offset
        if (from.dimension == "temperature" && baseValue < 0.0) {
            return "درجة الحرارة لا يمكن أن تقل عن الصفر المطلق."
        }
        val converted = (baseValue - to.offset) / to.factor
        if (!converted.isFinite() || kotlin.math.abs(converted) > 1.0e18) return null
        return format(value) + " " + from.symbol + " = " + format(converted) + " " + to.symbol + "."
    }

    private fun normalizeText(raw: String): String = raw.lowercase()
        .map { ch ->
            when (ch) {
                in '٠'..'٩' -> ('0'.code + ch.code - '٠'.code).toChar()
                in '۰'..'۹' -> ('0'.code + ch.code - '۰'.code).toChar()
                '٫' -> '.'
                '،' -> ' '
                else -> ch
            }
        }.joinToString("")
        .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace(Regex("\\s+"), " ").trim()

    private fun resolveUnit(raw: String): UnitDef? {
        val key = normalizeUnit(raw)
        return aliases[key] ?: aliases[key.removePrefix("ال")]
    }

    private fun normalizeUnit(raw: String): String = normalizeText(raw)
        .replace("ـ", "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), "")

    private fun format(value: Double): String =
        DecimalFormat("0.######", DecimalFormatSymbols(Locale.US)).format(
            if (kotlin.math.abs(value) < 0.0000005) 0.0 else value
        )
}
