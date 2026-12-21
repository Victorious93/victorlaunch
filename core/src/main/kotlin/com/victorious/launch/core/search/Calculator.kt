package com.victorious.launch.core.search

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Offline calculator for drawer search. A small recursive-descent parser over doubles:
 * `+ - * / % ^`, parentheses, unary minus, `×` `÷`, the constants `pi` and `e`, and the
 * functions `sqrt abs ln log sin cos tan` (radians). Nothing is evaluated with a script engine.
 *
 * [evaluate] returns null for anything that is not a complete expression with at least one
 * operator or function, so a plain number or an app name never shows a calculator row.
 */
object Calculator {
    fun evaluate(input: String): Double? {
        val text = normalize(input)
        if (text.isEmpty() || text.length > MAX_LEN) return null
        if (!looksLikeMath(text)) return null
        return try {
            val p = Parser(text)
            val v = p.parseExpression()
            if (!p.atEnd()) null else v.takeIf { it.isFinite() }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** Short display form: up to 12 significant digits, no trailing zeros, no exponent for normal sizes. */
    fun format(value: Double): String {
        if (value == 0.0) return "0"
        val bd = BigDecimal(value).round(MathContext(12, RoundingMode.HALF_EVEN)).stripTrailingZeros()
        val a = abs(value)
        return if (a >= 1e15 || a < 1e-9) bd.toString() else bd.toPlainString()
    }

    private fun normalize(s: String): String =
        s.trim().removePrefix("=").trim().lowercase()
            .replace('×', '*').replace('÷', '/').replace('−', '-')
            .replace("**", "^")

    private fun looksLikeMath(s: String): Boolean {
        val hasDigitOrConst = s.any { it.isDigit() } || CONSTANTS.keys.any { Regex("\\b$it\\b").containsMatchIn(s) }
        if (!hasDigitOrConst) return false
        val hasOp = s.drop(1).any { it in "+-*/%^" } || FUNCTIONS.keys.any { s.contains("$it(") }
        return hasOp && s.all { it.isDigit() || it.isLetter() || it in " .+-*/%^()" }
    }

    private class Parser(val s: String) {
        var i = 0

        fun atEnd(): Boolean {
            skip()
            return i >= s.length
        }

        fun parseExpression(): Double {
            var v = parseTerm()
            while (true) {
                skip()
                v = when (peek()) {
                    '+' -> { i++; v + parseTerm() }
                    '-' -> { i++; v - parseTerm() }
                    else -> return v
                }
            }
        }

        fun parseTerm(): Double {
            var v = parseFactor()
            while (true) {
                skip()
                v = when (peek()) {
                    '*' -> { i++; v * parseFactor() }
                    '/' -> {
                        i++
                        val d = parseFactor()
                        if (d == 0.0) throw IllegalArgumentException("division by zero")
                        v / d
                    }
                    '%' -> {
                        i++
                        val d = parseFactor()
                        if (d == 0.0) throw IllegalArgumentException("modulo by zero")
                        v % d
                    }
                    else -> return v
                }
            }
        }

        // Right-associative power binds tighter than unary minus on its left: -2^2 = -4.
        fun parseFactor(): Double {
            skip()
            if (peek() == '-') { i++; return -parseFactor() }
            if (peek() == '+') { i++; return parseFactor() }
            val base = parsePrimary()
            skip()
            if (peek() == '^') {
                i++
                return base.pow(parseFactor())
            }
            return base
        }

        fun parsePrimary(): Double {
            skip()
            val c = peek() ?: throw IllegalArgumentException("unexpected end")
            if (c == '(') {
                i++
                val v = parseExpression()
                skip()
                if (peek() != ')') throw IllegalArgumentException("missing )")
                i++
                return v
            }
            if (c.isDigit() || c == '.') return parseNumber()
            if (c.isLetter()) {
                val start = i
                while (i < s.length && s[i].isLetter()) i++
                val name = s.substring(start, i)
                CONSTANTS[name]?.let { return it }
                val fn = FUNCTIONS[name] ?: throw IllegalArgumentException("unknown name")
                skip()
                if (peek() != '(') throw IllegalArgumentException("function needs (")
                i++
                val arg = parseExpression()
                skip()
                if (peek() != ')') throw IllegalArgumentException("missing )")
                i++
                return fn(arg)
            }
            throw IllegalArgumentException("unexpected $c")
        }

        fun parseNumber(): Double {
            val start = i
            var dots = 0
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) {
                if (s[i] == '.') dots++
                i++
            }
            if (dots > 1) throw IllegalArgumentException("bad number")
            return s.substring(start, i).toDoubleOrNull() ?: throw IllegalArgumentException("bad number")
        }

        fun peek(): Char? = if (i < s.length) s[i] else null

        fun skip() {
            while (i < s.length && s[i] == ' ') i++
        }
    }

    private const val MAX_LEN = 200
    private val CONSTANTS = mapOf("pi" to Math.PI, "e" to Math.E)
    private val FUNCTIONS: Map<String, (Double) -> Double> =
        mapOf(
            "sqrt" to { x -> if (x < 0) throw IllegalArgumentException("sqrt of negative") else sqrt(x) },
            "abs" to { x -> abs(x) },
            "ln" to { x -> if (x <= 0) throw IllegalArgumentException("ln domain") else ln(x) },
            "log" to { x -> if (x <= 0) throw IllegalArgumentException("log domain") else log10(x) },
            "sin" to { x -> kotlin.math.sin(x) },
            "cos" to { x -> kotlin.math.cos(x) },
            "tan" to { x -> kotlin.math.tan(x) },
        )
}
