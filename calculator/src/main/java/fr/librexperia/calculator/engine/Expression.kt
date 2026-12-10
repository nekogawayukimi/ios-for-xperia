package fr.librexperia.calculator.engine

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Opérateurs binaires, avec leur priorité (le plus grand se calcule d'abord). */
enum class BinOp(val symbol: String, val precedence: Int, val rightAssoc: Boolean) {
    Add("+", 1, false),
    Sub("−", 1, false),
    Mul("×", 2, false),
    Div("÷", 2, false),
    Pow("^", 3, true),
    Root("ʸ√", 3, true),
    EE("E", 4, true),
}

/** Élément d'une expression en cours de saisie. */
sealed interface Tok {
    /** Nombre, avec le texte à afficher dans la ligne d'expression (« 1 250 », « sin(45) »). */
    data class Num(val value: BigDecimal, val label: String) : Tok
    data class Op(val op: BinOp) : Tok
    data object LParen : Tok
    data object RParen : Tok
}

/** Erreur de calcul (division par zéro, hors domaine, dépassement). */
class CalcError(message: String) : ArithmeticException(message)

/** Évaluation des expressions et opérations numériques (sans dépendance Android). */
object CalcMath {
    /** Précision interne des calculs. */
    val MC: MathContext = MathContext(34, RoundingMode.HALF_EVEN)

    /** Précision des résultats rendus à l'utilisateur (efface le bruit des doubles). */
    val RESULT_MC: MathContext = MathContext(15, RoundingMode.HALF_EVEN)

    private val MAX = BigDecimal("1e9999")

    /** Évalue une liste de jetons (parenthèses fermées automatiquement, opérateur final ignoré). */
    fun evaluate(tokens: List<Tok>): BigDecimal {
        val cleaned = tokens.toMutableList()
        while (cleaned.isNotEmpty() && (cleaned.last() is Tok.Op || cleaned.last() == Tok.LParen)) cleaned.removeAt(cleaned.lastIndex)
        if (cleaned.isEmpty()) return BigDecimal.ZERO
        val output = ArrayDeque<BigDecimal>()
        val ops = ArrayDeque<Tok>()

        fun apply(op: BinOp) {
            if (output.size < 2) throw CalcError("expression incomplète")
            val b = output.removeLast()
            val a = output.removeLast()
            output.addLast(binary(op, a, b))
        }

        for (t in cleaned) {
            when (t) {
                is Tok.Num -> output.addLast(t.value)
                Tok.LParen -> ops.addLast(t)
                Tok.RParen -> {
                    while (ops.isNotEmpty() && ops.last() != Tok.LParen) apply((ops.removeLast() as Tok.Op).op)
                    if (ops.isNotEmpty()) ops.removeLast()
                }
                is Tok.Op -> {
                    while (ops.isNotEmpty()) {
                        val top = ops.last()
                        if (top !is Tok.Op) break
                        val higher = top.op.precedence > t.op.precedence ||
                            (top.op.precedence == t.op.precedence && !t.op.rightAssoc)
                        if (!higher) break
                        apply(top.op)
                        ops.removeLast()
                    }
                    ops.addLast(t)
                }
            }
        }
        while (ops.isNotEmpty()) {
            val top = ops.removeLast()
            if (top is Tok.Op) apply(top.op)
        }
        if (output.size != 1) throw CalcError("expression incomplète")
        return clean(output.single())
    }

    fun binary(op: BinOp, a: BigDecimal, b: BigDecimal): BigDecimal = check(
        when (op) {
            BinOp.Add -> a.add(b, MC)
            BinOp.Sub -> a.subtract(b, MC)
            BinOp.Mul -> a.multiply(b, MC)
            BinOp.Div -> {
                if (b.signum() == 0) throw CalcError("division par zéro")
                a.divide(b, MC)
            }
            BinOp.Pow -> pow(a, b)
            BinOp.Root -> root(a, b)
            BinOp.EE -> a.multiply(pow(BigDecimal.TEN, b), MC)
        },
    )

    fun pow(a: BigDecimal, b: BigDecimal): BigDecimal {
        val intExp = b.toIntExactOrNull()
        if (intExp != null && kotlin.math.abs(intExp) <= 9999) {
            if (a.signum() == 0 && intExp < 0) throw CalcError("division par zéro")
            return if (intExp >= 0) a.pow(intExp, MC) else BigDecimal.ONE.divide(a.pow(-intExp, MC), MC)
        }
        if (a.signum() < 0) {
            // Racine impaire d'un négatif : (−8)^(1/3) = −2.
            val inv = BigDecimal.ONE.divide(b, MC).round(RESULT_MC)
            val n = inv.toIntExactOrNull()
            if (n != null && n % 2 != 0) return fromDouble(-Math.pow(-a.toDouble(), b.toDouble()))
            throw CalcError("hors domaine")
        }
        return fromDouble(Math.pow(a.toDouble(), b.toDouble()))
    }

    /** a ʸ√ b : racine b-ième de a. */
    fun root(a: BigDecimal, b: BigDecimal): BigDecimal {
        if (b.signum() == 0) throw CalcError("racine d'ordre zéro")
        val n = b.toIntExactOrNull()
        if (a.signum() < 0) {
            if (n != null && n % 2 != 0) return fromDouble(-Math.pow(-a.toDouble(), 1.0 / n)).let(::snapInteger)
            throw CalcError("hors domaine")
        }
        if (n == 2) return a.sqrt(MC)
        return snapInteger(fromDouble(Math.pow(a.toDouble(), 1.0 / b.toDouble())))
    }

    /** Arrondit 2,9999999999999996 à 3 : les racines exactes restent entières. */
    fun snapInteger(v: BigDecimal): BigDecimal {
        val r = v.setScale(0, RoundingMode.HALF_EVEN)
        return if (v.subtract(r).abs() < BigDecimal("1e-12") * (r.abs().max(BigDecimal.ONE))) r else v
    }

    fun fromDouble(d: Double): BigDecimal {
        if (d.isNaN()) throw CalcError("hors domaine")
        if (d.isInfinite()) throw CalcError("dépassement")
        return BigDecimal(d).round(RESULT_MC)
    }

    fun check(v: BigDecimal): BigDecimal {
        if (v.abs() > MAX) throw CalcError("dépassement")
        return v
    }

    /** Résultat présentable : 15 chiffres significatifs, zéros inutiles retirés. */
    fun clean(v: BigDecimal): BigDecimal {
        val r = v.round(RESULT_MC)
        return if (r.signum() == 0) BigDecimal.ZERO else r.stripTrailingZeros()
    }

    private fun BigDecimal.toIntExactOrNull(): Int? = try {
        stripTrailingZeros().intValueExact()
    } catch (_: ArithmeticException) {
        null
    }
}
