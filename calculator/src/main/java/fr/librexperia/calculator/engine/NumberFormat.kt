package fr.librexperia.calculator.engine

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Mise en forme française : espace fine insécable entre les milliers, virgule décimale. */
object CalcFormat {
    const val GROUP = ' '

    /**
     * Formate [v] avec au plus [maxDigits] chiffres significatifs.
     * Passe en notation scientifique (« 1,5e20 ») pour les très grands et très petits nombres.
     */
    fun value(v: BigDecimal, maxDigits: Int = 12): String {
        if (v.signum() == 0) return "0"
        val r = v.round(MathContext(maxDigits, RoundingMode.HALF_EVEN)).stripTrailingZeros()
        val abs = r.abs()
        val scientific = abs >= BigDecimal.TEN.pow(maxDigits) || abs < BigDecimal("1e-8")
        if (scientific) {
            val exponent = r.precision() - r.scale() - 1
            val mantissa = r.movePointLeft(exponent).stripTrailingZeros()
            return plain(mantissa) + "e" + exponent
        }
        return plain(r)
    }

    private fun plain(v: BigDecimal): String {
        val s = v.toPlainString()
        val negative = s.startsWith("-")
        val body = s.removePrefix("-")
        val intPart = body.substringBefore('.')
        val frac = body.substringAfter('.', "")
        return buildString {
            if (negative) append('-')
            append(group(intPart))
            if (frac.isNotEmpty()) append(',').append(frac)
        }
    }

    /** Formate une saisie en cours (« 1250. » → « 1 250, »), sans arrondi. */
    fun typed(text: String): String {
        val negative = text.startsWith("-")
        val body = text.removePrefix("-")
        val intPart = body.substringBefore('.')
        val hasDot = '.' in body
        val frac = body.substringAfter('.', "")
        return buildString {
            if (negative) append('-')
            append(group(intPart.ifEmpty { "0" }))
            if (hasDot) append(',').append(frac)
        }
    }

    fun group(digits: String): String {
        if (digits.length <= 3) return digits
        val sb = StringBuilder()
        val first = digits.length % 3
        if (first > 0) sb.append(digits, 0, first)
        var i = first
        while (i < digits.length) {
            if (sb.isNotEmpty()) sb.append(GROUP)
            sb.append(digits, i, i + 3)
            i += 3
        }
        return sb.toString()
    }

    /** Lit un nombre collé depuis le presse-papiers (« 1 250,5 », « -3.2e4 »). */
    fun parse(text: String): BigDecimal? {
        val s = text.trim()
            .replace(GROUP.toString(), "").replace(" ", "").replace(" ", "")
            .replace('−', '-')
        if (s.isEmpty()) return null
        val normalized = if (',' in s && '.' in s) {
            // « 1.250,5 » ou « 1,250.5 » : le dernier séparateur est la décimale.
            if (s.lastIndexOf(',') > s.lastIndexOf('.')) s.replace(".", "").replace(',', '.') else s.replace(",", "")
        } else {
            s.replace(',', '.')
        }
        return runCatching { BigDecimal(normalized) }.getOrNull()
    }
}
