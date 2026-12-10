package fr.librexperia.data

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Petit évaluateur d'expressions pour la recherche du launcher (« 12*7+3 »)
 * et la calculatrice : + − × ÷ %, parenthèses, priorité des opérateurs.
 */
object QuickMath {
    private val MC = MathContext(16, RoundingMode.HALF_EVEN)

    /** Renvoie le résultat si [input] ressemble à un calcul, sinon null. */
    fun evaluateOrNull(input: String): BigDecimal? {
        val s = normalize(input)
        if (s.isEmpty() || s.none { it in "+-*/%^" } || s.any { it !in "0123456789.+-*/%()^ " }) return null
        return runCatching { Parser(s.replace(" ", "")).parse() }.getOrNull()
    }

    fun normalize(input: String): String = input.trim()
        .replace('×', '*').replace('x', '*').replace('X', '*')
        .replace('÷', '/').replace(':', '/')
        .replace('−', '-').replace(',', '.')

    fun format(value: BigDecimal): String {
        val stripped = value.round(MathContext(12, RoundingMode.HALF_EVEN)).stripTrailingZeros()
        val plain = if (stripped.abs() >= BigDecimal("1e12") || (stripped.signum() != 0 && stripped.abs() < BigDecimal("1e-9"))) {
            stripped.toString()
        } else {
            stripped.toPlainString()
        }
        return plain.replace('.', ',')
    }

    private class Parser(val s: String) {
        var i = 0

        fun parse(): BigDecimal {
            val v = expr()
            require(i == s.length) { "caractère inattendu" }
            return v
        }

        private fun expr(): BigDecimal {
            var v = term()
            while (i < s.length && (s[i] == '+' || s[i] == '-')) {
                val op = s[i++]
                val r = term()
                v = if (op == '+') v.add(r, MC) else v.subtract(r, MC)
            }
            return v
        }

        private fun term(): BigDecimal {
            var v = power()
            while (i < s.length && (s[i] == '*' || s[i] == '/' || s[i] == '%')) {
                val op = s[i++]
                if (op == '%' && (i >= s.length || s[i] in "+-*/)")) {
                    v = v.divide(BigDecimal(100), MC)
                    continue
                }
                val r = power()
                v = when (op) {
                    '*' -> v.multiply(r, MC)
                    '/' -> v.divide(r, MC)
                    else -> v.remainder(r, MC)
                }
            }
            return v
        }

        private fun power(): BigDecimal {
            val base = unary()
            if (i < s.length && s[i] == '^') {
                i++
                val exp = power()
                return BigDecimal(Math.pow(base.toDouble(), exp.toDouble()), MC)
            }
            return base
        }

        private fun unary(): BigDecimal {
            if (i < s.length && s[i] == '-') { i++; return unary().negate() }
            if (i < s.length && s[i] == '+') { i++; return unary() }
            return atom()
        }

        private fun atom(): BigDecimal {
            if (i < s.length && s[i] == '(') {
                i++
                val v = expr()
                require(i < s.length && s[i] == ')') { "parenthèse manquante" }
                i++
                return v
            }
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            require(i > start) { "nombre attendu" }
            return BigDecimal(s.substring(start, i))
        }
    }
}
