package fr.librexperia.calculator.engine

import java.math.BigDecimal
import java.math.BigInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor

enum class AngleMode { Degrees, Radians }

/**
 * Fonctions à un argument du mode scientifique. Elles s'appliquent tout de suite à la
 * valeur affichée, comme sur une calculatrice de poche.
 * [label] construit le texte de la ligne d'expression à partir de l'argument.
 */
enum class UnaryFn(val key: String, val label: (String) -> String) {
    Square("x²", { "$it²" }),
    Cube("x³", { "$it³" }),
    Exp("eˣ", { "e^$it" }),
    Pow10("10ˣ", { "10^$it" }),
    Pow2("2ˣ", { "2^$it" }),
    Reciprocal("¹/x", { "1/$it" }),
    Sqrt("²√x", { "√$it" }),
    Cbrt("³√x", { "³√$it" }),
    Ln("ln", { "ln($it)" }),
    Log10("log₁₀", { "log($it)" }),
    Log2("log₂", { "log₂($it)" }),
    Factorial("x!", { "$it!" }),
    Sin("sin", { "sin($it)" }),
    Cos("cos", { "cos($it)" }),
    Tan("tan", { "tan($it)" }),
    Asin("sin⁻¹", { "sin⁻¹($it)" }),
    Acos("cos⁻¹", { "cos⁻¹($it)" }),
    Atan("tan⁻¹", { "tan⁻¹($it)" }),
    Sinh("sinh", { "sinh($it)" }),
    Cosh("cosh", { "cosh($it)" }),
    Tanh("tanh", { "tanh($it)" }),
    Asinh("sinh⁻¹", { "sinh⁻¹($it)" }),
    Acosh("cosh⁻¹", { "cosh⁻¹($it)" }),
    Atanh("tanh⁻¹", { "tanh⁻¹($it)" }),
    ;

    /** Variante proposée par la touche « 2nd ». */
    val second: UnaryFn
        get() = when (this) {
            Exp -> Pow2
            Ln -> Log2
            Sin -> Asin
            Cos -> Acos
            Tan -> Atan
            Sinh -> Asinh
            Cosh -> Acosh
            Tanh -> Atanh
            else -> this
        }

    fun apply(x: BigDecimal, angle: AngleMode): BigDecimal {
        val mc = CalcMath.MC
        val d = x.toDouble()
        val r = when (this) {
            Square -> x.multiply(x, mc)
            Cube -> x.pow(3, mc)
            Exp -> CalcMath.fromDouble(Math.exp(d))
            Pow10 -> CalcMath.pow(BigDecimal.TEN, x)
            Pow2 -> CalcMath.pow(BigDecimal(2), x)
            Reciprocal -> {
                if (x.signum() == 0) throw CalcError("division par zéro")
                BigDecimal.ONE.divide(x, mc)
            }
            Sqrt -> {
                if (x.signum() < 0) throw CalcError("hors domaine")
                x.sqrt(mc)
            }
            Cbrt -> CalcMath.root(x, BigDecimal(3))
            Ln -> {
                if (x.signum() <= 0) throw CalcError("hors domaine")
                CalcMath.fromDouble(Math.log(d))
            }
            Log10 -> {
                if (x.signum() <= 0) throw CalcError("hors domaine")
                CalcMath.snapInteger(CalcMath.fromDouble(Math.log10(d)))
            }
            Log2 -> {
                if (x.signum() <= 0) throw CalcError("hors domaine")
                CalcMath.snapInteger(CalcMath.fromDouble(Math.log(d) / Math.log(2.0)))
            }
            Factorial -> factorial(x)
            Sin, Cos, Tan -> trig(this, x, angle)
            Asin -> {
                if (abs(d) > 1) throw CalcError("hors domaine")
                fromRadians(Math.asin(d), angle)
            }
            Acos -> {
                if (abs(d) > 1) throw CalcError("hors domaine")
                fromRadians(Math.acos(d), angle)
            }
            Atan -> fromRadians(Math.atan(d), angle)
            Sinh -> CalcMath.fromDouble(Math.sinh(d))
            Cosh -> CalcMath.fromDouble(Math.cosh(d))
            Tanh -> CalcMath.fromDouble(Math.tanh(d))
            Asinh -> CalcMath.fromDouble(Math.log(d + Math.sqrt(d * d + 1)))
            Acosh -> {
                if (d < 1) throw CalcError("hors domaine")
                CalcMath.fromDouble(Math.log(d + Math.sqrt(d * d - 1)))
            }
            Atanh -> {
                if (abs(d) >= 1) throw CalcError("hors domaine")
                CalcMath.fromDouble(0.5 * Math.log((1 + d) / (1 - d)))
            }
        }
        return CalcMath.clean(CalcMath.check(r))
    }

    private companion object {
        fun fromRadians(r: Double, angle: AngleMode): BigDecimal =
            CalcMath.snapInteger(CalcMath.fromDouble(if (angle == AngleMode.Degrees) Math.toDegrees(r) else r))

        fun trig(fn: UnaryFn, x: BigDecimal, angle: AngleMode): BigDecimal {
            if (angle == AngleMode.Degrees) {
                // Valeurs exactes aux angles remarquables : sin(180°) = 0, tan(90°) indéfini.
                val deg = x.remainder(BigDecimal(360)).let { if (it.signum() < 0) it.add(BigDecimal(360)) else it }
                if (deg.stripTrailingZeros().scale() <= 0) {
                    when (deg.toInt()) {
                        0 -> return when (fn) { Sin, Tan -> BigDecimal.ZERO; else -> BigDecimal.ONE }
                        90 -> return when (fn) { Sin -> BigDecimal.ONE; Cos -> BigDecimal.ZERO; else -> throw CalcError("hors domaine") }
                        180 -> return when (fn) { Sin, Tan -> BigDecimal.ZERO; else -> BigDecimal.ONE.negate() }
                        270 -> return when (fn) { Sin -> BigDecimal.ONE.negate(); Cos -> BigDecimal.ZERO; else -> throw CalcError("hors domaine") }
                        30, 150 -> if (fn == Sin) return BigDecimal("0.5")
                        210, 330 -> if (fn == Sin) return BigDecimal("-0.5")
                        60, 300 -> if (fn == Cos) return BigDecimal("0.5")
                        120, 240 -> if (fn == Cos) return BigDecimal("-0.5")
                        45, 225 -> if (fn == Tan) return BigDecimal.ONE
                        135, 315 -> if (fn == Tan) return BigDecimal.ONE.negate()
                    }
                }
            }
            val rad = if (angle == AngleMode.Degrees) Math.toRadians(x.toDouble()) else x.toDouble()
            val v = when (fn) {
                Sin -> Math.sin(rad)
                Cos -> Math.cos(rad)
                else -> Math.tan(rad)
            }
            return if (abs(v) < 1e-15) BigDecimal.ZERO else CalcMath.fromDouble(v)
        }

        fun factorial(x: BigDecimal): BigDecimal {
            val stripped = x.stripTrailingZeros()
            if (stripped.scale() <= 0) {
                if (x.signum() < 0) throw CalcError("hors domaine")
                val n = x.toBigInteger()
                if (n > BigInteger.valueOf(3000)) throw CalcError("dépassement")
                var acc = BigInteger.ONE
                for (i in 2..n.toInt()) acc = acc.multiply(BigInteger.valueOf(i.toLong()))
                return BigDecimal(acc)
            }
            // Non entier : x! = Γ(x + 1).
            val d = x.toDouble()
            if (d > 170 || (d < 0 && d == floor(d))) throw CalcError("hors domaine")
            return CalcMath.fromDouble(gamma(d + 1))
        }

        /** Approximation de Lanczos (g = 7, 9 coefficients). */
        fun gamma(z: Double): Double {
            if (z < 0.5) return PI / (Math.sin(PI * z) * gamma(1 - z))
            val g = 7.0
            val c = doubleArrayOf(
                0.99999999999980993, 676.5203681218851, -1259.1392167224028,
                771.32342877765313, -176.61502916214059, 12.507343278686905,
                -0.13857109526572012, 9.9843695780195716e-6, 1.5056327351493116e-7,
            )
            val zz = z - 1
            var a = c[0]
            val t = zz + g + 0.5
            for (i in 1 until 9) a += c[i] / (zz + i)
            return Math.sqrt(2 * PI) * Math.pow(t, zz + 0.5) * Math.exp(-t) * a
        }
    }
}
