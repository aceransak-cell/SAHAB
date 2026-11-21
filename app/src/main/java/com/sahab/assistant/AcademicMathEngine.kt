package com.sahab.assistant

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object AcademicMathEngine {
    fun answer(question: String): String? {
        var expression = normalizeDigits(question.lowercase())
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

    private fun format(value: Double): String? {
        if (!value.isFinite() || kotlin.math.abs(value) > 1.0e15) return null
        val symbols = DecimalFormatSymbols(Locale.US)
        return DecimalFormat("0.########", symbols).format(if (kotlin.math.abs(value) < 1.0e-10) 0.0 else value)
    }

    private fun normalizeDigits(value: String): String = value.map { ch ->
        when (ch) {
            '٠' -> '0'; '١' -> '1'; '٢' -> '2'; '٣' -> '3'; '٤' -> '4'
            '٥' -> '5'; '٦' -> '6'; '٧' -> '7'; '٨' -> '8'; '٩' -> '9'
            '٫' -> '.'
            else -> ch
        }
    }.joinToString("")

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
