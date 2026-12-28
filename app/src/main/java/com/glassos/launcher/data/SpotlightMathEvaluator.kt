package com.glassos.launcher.data

import java.text.DecimalFormat
import kotlin.math.pow

/**
 * Lightweight, zero-allocation Spotlight math evaluator supporting +, -, *, /, %, ^, and parentheses.
 * Examples: "245 * 18", "(1200 + 350) / 4", "15% * 800"
 */
object SpotlightMathEvaluator {

    private val allowedPattern = Regex("""^[0-9+\-*/().%\s^x×÷]+$""")
    private val thousands = Regex("""(?<=\d),(?=\d{3}(?!\d))""")
    private val operatorPattern = Regex("""[+\-*/^%x×÷]""")
    private val formatter = DecimalFormat("#,##0.########")

    fun evaluateOrNull(raw: String): String? {
        // 1,200 is one number
        val trimmed = raw.trim().replace(thousands, "")
        if (trimmed.length < 2) return null
        if (!allowedPattern.matches(trimmed)) return null
        if (!operatorPattern.containsMatchIn(trimmed)) return null

        val normalized = trimmed
            .replace('×', '*')
            .replace('x', '*')
            .replace('÷', '/')
            .replace("%", "/100")
            .replace(" ", "")

        return runCatching {
            val parser = Parser(normalized)
            val result = parser.parseExpression()
            if (!parser.isAtEnd() || result.isNaN() || result.isInfinite()) {
                null
            } else {
                formatter.format(result)
            }
        }.getOrNull()
    }

    private class Parser(private val input: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= input.length

        private fun peek(): Char? = input.getOrNull(pos)

        fun parseExpression(): Double {
            var value = parseTerm()
            while (true) {
                when (peek()) {
                    '+' -> { pos++; value += parseTerm() }
                    '-' -> { pos++; value -= parseTerm() }
                    else -> return value
                }
            }
        }

        private fun parseTerm(): Double {
            var value = parsePower()
            while (true) {
                when (peek()) {
                    '*' -> { pos++; value *= parsePower() }
                    '/' -> {
                        pos++
                        val denom = parsePower()
                        if (denom == 0.0) error("Division by zero")
                        value /= denom
                    }
                    else -> return value
                }
            }
        }

        private fun parsePower(): Double {
            var value = parseUnary()
            if (peek() == '^') {
                pos++
                value = value.pow(parsePower())
            }
            return value
        }

        private fun parseUnary(): Double {
            return when (peek()) {
                '+' -> { pos++; parseUnary() }
                '-' -> { pos++; -parseUnary() }
                else -> parseFactor()
            }
        }

        private fun parseFactor(): Double {
            if (peek() == '(') {
                pos++
                val inner = parseExpression()
                if (peek() != ')') error("Missing closing parenthesis")
                pos++
                return inner
            }
            val start = pos
            while (peek()?.let { it.isDigit() || it == '.' } == true) {
                pos++
            }
            if (start == pos) error("Expected number")
            return input.substring(start, pos).toDouble()
        }
    }
}
