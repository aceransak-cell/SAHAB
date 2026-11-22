package com.sahab.assistant

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object AcademicMathEngine {
    fun answer(question: String): String? {
        var expression = normalizeArabicNumberWords(AcademicTextNormalizer.normalize(question))
        val percentage = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(?:%|بالمئة|بالمية)\\s*من\\s*([0-9]+(?:\\.[0-9]+)?)").find(expression)
        if (percentage != null && listOf("احسب", "كم", "يساوي").any(expression::contains)) {
            val part = percentage.groupValues[1].toDoubleOrNull() ?: return null
            val whole = percentage.groupValues[2].toDoubleOrNull() ?: return null
            return format(part / 100.0 * whole)?.let { "الناتج هو $it." }
        }

        val linearEquation = Regex("""(?:حل(?:\s+المعادلة)?\s*)?([+-]?\d+(?:\.\d+)?)\s*[xس]\s*([+-]\s*\d+(?:\.\d+)?)?\s*=\s*([+-]?\d+(?:\.\d+)?)""")
            .find(expression)
        if (linearEquation != null) {
            val coefficient = linearEquation.groupValues[1].toDoubleOrNull() ?: return null
            val constant = linearEquation.groupValues[2].replace(" ", "").ifBlank { "0" }.toDoubleOrNull() ?: return null
            val rightSide = linearEquation.groupValues[3].toDoubleOrNull() ?: return null
            if (coefficient == 0.0) return null
            return format((rightSide - constant) / coefficient)?.let { "حل المعادلة: س = $it." }
        }

        val squareRoot = Regex("""(?:الجذر التربيعي|جذر)\s*(?:لـ|ل)?\s*([+-]?\d+(?:\.\d+)?)""").find(expression)
        if (squareRoot != null) {
            val radicand = squareRoot.groupValues[1].toDoubleOrNull() ?: return null
            if (radicand < 0.0) return "لا يوجد جذر تربيعي حقيقي لعدد سالب."
            return format(kotlin.math.sqrt(radicand))?.let { "الجذر التربيعي هو $it." }
        }

        if (!listOf("احسب", "كم يساوي", "ناتج", "يساوي").any(expression::contains)) return null
        expression = expression
            .replace("احسب لي", "").replace("احسب", "")
            .replace("كم يساوي", "").replace("ما ناتج", "")
            .replace("مضروب في", "*").replace("ضرب", "*")
            .replace("زائد", "+").replace("جمع", "+")
            .replace("ناقص", "-").replace("طرح", "-")
            .replace("قسمة على", "/").replace("مقسوم على", "/")
            .replace("يساوي", "").replace("يساوي", "")
            .replace("×", "*").replace("÷", "/")
            .replace("في", "*")
            .replace(" ", "")

        val result = try {
            ExpressionParser(expression).parse()
        } catch (_: IllegalArgumentException) {
            null
        } ?: return null
        return format(result)?.let { "الناتج الحسابي هو $it." }
    }


    /**
     * Converts spoken Arabic cardinal numbers into bounded decimal tokens before
     * expression parsing. Non-number words and the original user payload remain
     * untouched outside the local calculation expression.
     */
    private fun normalizeArabicNumberWords(source: String): String {
        val units = mapOf(
            "صفر" to 0L, "واحد" to 1L, "واحدة" to 1L, "احد" to 1L, "احدة" to 1L, "احدى" to 1L,
            "اثنان" to 2L, "اثنين" to 2L, "اثنتان" to 2L, "اثنتين" to 2L, "ثنين" to 2L,
            "ثلاث" to 3L, "ثلاثة" to 3L, "اربع" to 4L, "اربعة" to 4L,
            "خمس" to 5L, "خمسة" to 5L, "ست" to 6L, "ستة" to 6L,
            "سبع" to 7L, "سبعة" to 7L, "ثمان" to 8L, "ثمانية" to 8L,
            "تسع" to 9L, "تسعة" to 9L, "عشر" to 10L, "عشرة" to 10L,
            "احدعشر" to 11L, "احدعشرة" to 11L, "اثناعشر" to 12L, "اثنتاعشر" to 12L,
            "ثلاثةعشر" to 13L, "اربعةعشر" to 14L, "خمسةعشر" to 15L,
            "ستةعشر" to 16L, "سبعةعشر" to 17L, "ثمانيةعشر" to 18L, "تسعةعشر" to 19L
        )
        val tens = mapOf(
            "عشرون" to 20L, "عشرين" to 20L, "ثلاثون" to 30L, "ثلاثين" to 30L,
            "اربعون" to 40L, "اربعين" to 40L, "خمسون" to 50L, "خمسين" to 50L,
            "ستون" to 60L, "ستين" to 60L, "سبعون" to 70L, "سبعين" to 70L,
            "ثمانون" to 80L, "ثمانين" to 80L, "تسعون" to 90L, "تسعين" to 90L
        )
        val hundreds = mapOf(
            "مئة" to 100L, "مائه" to 100L, "مائة" to 100L,
            "مئتان" to 200L, "مئتين" to 200L, "مائتان" to 200L, "مائتين" to 200L,
            "ثلاثمئة" to 300L, "اربعمئة" to 400L, "خمسمئة" to 500L,
            "ستمئة" to 600L, "سبعمئة" to 700L, "ثمانمئة" to 800L, "تسعمئة" to 900L
        )
        val scales = mapOf("الف" to 1_000L, "الاف" to 1_000L, "مليون" to 1_000_000L)
        fun value(token: String): Long? = units[token] ?: tens[token] ?: hundreds[token] ?: scales[token]

        val tokens = source.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val output = mutableListOf<String>()
        var index = 0
        while (index < tokens.size) {
            val first = tokens[index].removePrefix("و")
            if (value(first) == null) {
                output += tokens[index++]
                continue
            }
            var total = 0L
            var group = 0L
            var consumed = false
            while (index < tokens.size) {
                val token = tokens[index].removePrefix("و")
                val number = value(token) ?: break
                consumed = true
                when {
                    token in scales -> {
                        val multiplier = group.coerceAtLeast(1L)
                        if (multiplier > 999L || total > 1_000_000L) break
                        total += multiplier * number
                        group = 0L
                    }
                    token in hundreds || token in tens -> group += number
                    else -> group += number
                }
                if (total + group > 1_000_000_000L) break
                index++
            }
            if (consumed) output += (total + group).toString() else output += tokens[index++]
        }
        return output.joinToString(" ")
    }

    private fun format(value: Double): String? {
        if (!value.isFinite() || kotlin.math.abs(value) > 1.0e15) return null
        val symbols = DecimalFormatSymbols(Locale.US)
        return DecimalFormat("0.########", symbols).format(if (kotlin.math.abs(value) < 1.0e-10) 0.0 else value)
    }

    private class ExpressionParser(private val source: String) {
        private val tokens = Regex("\\d+(?:\\.\\d+)?|[()+\\-*/^]").findAll(source).map { it.value }.toList()
        private var index = 0

        fun parse(): Double {
            require(source.length <= 120 && tokens.size <= 64 &&
                tokens.isNotEmpty() && tokens.joinToString("") == source) { "Invalid expression" }
            val value = expression()
            require(index == tokens.size && value.isFinite()) { "Invalid expression" }
            return value
        }

        private fun expression(): Double {
            var value = term()
            while (peek("+") || peek("-")) {
                val operator = take()
                val right = term()
                value = if (operator == "+") value + right else value - right
            }
            return value
        }

        private fun term(): Double {
            var value = power()
            while (peek("*") || peek("/")) {
                val operator = take()
                val right = power()
                if (operator == "/" && right == 0.0) throw IllegalArgumentException("Division by zero")
                value = if (operator == "*") value * right else value / right
            }
            return value
        }

        private fun power(): Double {
            val base = unary()
            if (!peek("^")) return base
            take()
            val exponent = unary()
            require(kotlin.math.abs(exponent) <= 12.0) { "Exponent out of range" }
            return base.powSafe(exponent)
        }

        private fun unary(): Double {
            if (peek("+")) { take(); return unary() }
            if (peek("-")) { take(); return -unary() }
            return primary()
        }

        private fun primary(): Double {
            if (peek("(")) {
                take()
                val value = expression()
                require(peek(")")) { "Missing closing parenthesis" }
                take()
                return value
            }
            val token = take()
            return token.toDoubleOrNull() ?: throw IllegalArgumentException("Expected number")
        }

        private fun peek(value: String): Boolean = tokens.getOrNull(index) == value
        private fun take(): String = tokens.getOrNull(index++) ?: throw IllegalArgumentException("Unexpected end")
        private fun Double.powSafe(exponent: Double): Double = Math.pow(this, exponent)
    }
}
