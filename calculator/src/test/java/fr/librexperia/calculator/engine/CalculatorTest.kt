package fr.librexperia.calculator.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import kotlin.random.Random

class CalculatorTest {
    private val nb = CalcFormat.GROUP

    /** Tape une suite de touches : chiffres, « , », + - * / ^ ( ) = % n (±) c (C/AC) b (effacer). */
    private fun Calculator.keys(s: String): Calculator {
        for (ch in s) {
            when (ch) {
                in '0'..'9' -> digit(ch - '0')
                ',' -> decimal()
                '+' -> operator(BinOp.Add)
                '-' -> operator(BinOp.Sub)
                '*' -> operator(BinOp.Mul)
                '/' -> operator(BinOp.Div)
                '^' -> operator(BinOp.Pow)
                'r' -> operator(BinOp.Root)
                'E' -> operator(BinOp.EE)
                '(' -> openParen()
                ')' -> closeParen()
                '=' -> equals()
                '%' -> percent()
                'n' -> negate()
                'c' -> clear()
                'b' -> backspace()
                ' ' -> {}
                else -> error("touche inconnue $ch")
            }
        }
        return this
    }

    private fun main(s: String) = Calculator().keys(s).display().main

    @Test fun additionSimple() = assertEquals("5", main("2+3="))
    @Test fun prioriteDesOperateurs() = assertEquals("14", main("2+3*4="))
    @Test fun parentheses() = assertEquals("20", main("(2+3)*4="))
    @Test fun parenthesesFermeesAutomatiquement() = assertEquals("20", main("4*(2+3="))
    @Test fun multiplicationImplicite() = assertEquals("10", main("2(5)="))
    @Test fun decimalesExactes() = assertEquals("0,3", main("0,1+0,2="))
    @Test fun milliers() = assertEquals("15${nb}000", main("1250*12="))
    @Test fun divisionParZero() = assertEquals("Erreur", main("5/0="))
    @Test fun apresErreurUnChiffreRepart() = assertEquals("7", main("5/0=7"))
    @Test fun divisionPeriodique() = assertEquals("0,333333333333", main("1/3="))
    @Test fun puissance() = assertEquals("1${nb}024", main("2^10="))
    @Test fun puissanceAssociativeADroite() = assertEquals("512", main("2^3^2="))
    @Test fun racineYieme() = assertEquals("3", main("27r3="))
    @Test fun racineImpaireNegative() = assertEquals("-2", main("8nr3="))
    @Test fun notationEE() = assertEquals("1${nb}500", main("1,5E3="))

    @Test fun egalRepete() = assertEquals("11", main("2+3==="))
    @Test fun egalRepeteMultiplication() = assertEquals("40", main("5*2==="))
    @Test fun changerDOperateur() = assertEquals("6", main("3+*2="))
    @Test fun resultatReutilise() = assertEquals("10", main("2+3=*2="))
    @Test fun nouveauCalculApresEgal() = assertEquals("4", main("2+3=4"))

    @Test fun pourcentageSimple() = assertEquals("0,5", main("50%"))
    @Test fun pourcentageAjoute() = assertEquals("220", main("200+10%="))
    @Test fun pourcentageRetire() = assertEquals("180", main("200-10%="))
    @Test fun pourcentageMultiplie() = assertEquals("20", main("200*10%="))

    @Test fun changementDeSigne() = assertEquals("-12", main("12n"))
    @Test fun changementDeSigneAvantSaisie() = assertEquals("-5", main("n5"))
    @Test fun moinsMoins() = assertEquals("8", main("5-3n="))
    @Test fun signeDuResultat() = assertEquals("-5", main("2+3=n"))

    @Test fun effacerLeDernierChiffre() = assertEquals("12", main("123b"))
    @Test fun effacerToutLeNombre() = assertEquals("0", main("1bb"))
    @Test fun saisieDecimale() = assertEquals("0,", main(","))
    @Test fun uneSeuleVirgule() = assertEquals("1,5", main("1,,5"))
    @Test fun zerosEnTete() = assertEquals("7", main("007"))
    @Test fun limiteDeChiffres() = assertEquals("1${nb}234${nb}567${nb}890${nb}123${nb}456", main("12345678901234567"))

    @Test fun clearPuisAllClear() {
        val c = Calculator().keys("5+3")
        assertEquals(Calculator.BACKSPACE, c.display().clearLabel)
        c.clearKey()
        assertEquals("AC", c.display().clearLabel)
        assertEquals(BinOp.Add, c.display().pendingOp)
        c.keys("4=")
        assertEquals("9", c.display().main)
        c.clear()
        assertEquals("0", c.display().main)
        assertEquals("", c.display().expression)
    }

    @Test fun ligneDExpression() {
        val c = Calculator().keys("1250*12")
        assertEquals("1${nb}250 × 12", c.display().expression)
        c.equals()
        assertEquals("1${nb}250 × 12", c.display().expression)
        assertEquals("15${nb}000", c.display().main)
    }

    @Test fun apercuPendantLaSaisie() {
        val c = Calculator().keys("2+3*")
        assertEquals("5", c.display().main)
        assertEquals(BinOp.Mul, c.display().pendingOp)
    }

    @Test fun historique() {
        val c = Calculator()
        var saved: HistoryEntry? = null
        c.onHistory = { saved = it }
        c.keys("6*7=")
        assertEquals("42", saved?.result)
        assertEquals("6 × 7", c.history.first().expression)
    }

    // ---------- Mode scientifique ----------

    private fun sci(setup: Calculator.() -> Unit): String = Calculator().apply(setup).display().main

    @Test fun sinusEnDegres() = assertEquals("0,707106781187", sci { keys("45"); unary(UnaryFn.Sin) })
    @Test fun sinusExact() = assertEquals("0,5", sci { keys("30"); unary(UnaryFn.Sin) })
    @Test fun sinus180() = assertEquals("0", sci { keys("180"); unary(UnaryFn.Sin) })
    @Test fun tangente90() = assertEquals("Erreur", sci { keys("90"); unary(UnaryFn.Tan) })
    @Test fun cosinusRadians() = assertEquals("-1", sci { toggleAngle(); pi(); unary(UnaryFn.Cos) })
    @Test fun arcSinus() = assertEquals("30", sci { keys("0,5"); unary(UnaryFn.Asin) })
    @Test fun arcSinusHorsDomaine() = assertEquals("Erreur", sci { keys("2"); unary(UnaryFn.Asin) })
    @Test fun carre() = assertEquals("144", sci { keys("12"); unary(UnaryFn.Square) })
    @Test fun racineCarree() = assertEquals("1,41421356237", sci { keys("2"); unary(UnaryFn.Sqrt) })
    @Test fun racineCubique() = assertEquals("3", sci { keys("27"); unary(UnaryFn.Cbrt) })
    @Test fun racineNegative() = assertEquals("Erreur", sci { keys("4n"); unary(UnaryFn.Sqrt) })
    @Test fun logarithme() = assertEquals("3", sci { keys("1000"); unary(UnaryFn.Log10) })
    @Test fun logarithmeNeperien() = assertEquals("1", sci { e(); unary(UnaryFn.Ln) })
    @Test fun logZero() = assertEquals("Erreur", sci { keys("0"); unary(UnaryFn.Ln) })
    @Test fun inverse() = assertEquals("0,25", sci { keys("4"); unary(UnaryFn.Reciprocal) })
    @Test fun factorielle() = assertEquals("3${nb}628${nb}800", sci { keys("10"); unary(UnaryFn.Factorial) })
    @Test fun factorielleGrande() = assertEquals("9,33262154439e157", sci { keys("100"); unary(UnaryFn.Factorial) })
    @Test fun factorielleDemi() = assertEquals("0,886226925453", sci { keys("0,5"); unary(UnaryFn.Factorial) })
    @Test fun exponentielle() = assertEquals("7,38905609893", sci { keys("2"); unary(UnaryFn.Exp) })
    @Test fun puissanceDeDix() = assertEquals("1${nb}000", sci { keys("3"); unary(UnaryFn.Pow10) })
    @Test fun sinusHyperbolique() = assertEquals("0", sci { keys("0"); unary(UnaryFn.Sinh) })
    @Test fun fonctionDansUnCalcul() = assertEquals("4", sci { keys("3+"); keys("30"); unary(UnaryFn.Sin); keys("*2=") })
    @Test fun fonctionSurParentheses() = assertEquals("25", sci { keys("(2+3)"); unary(UnaryFn.Square); equals() })
    @Test fun fonctionSurResultat() = assertEquals("100", sci { keys("5*2="); unary(UnaryFn.Square) })
    @Test fun piFoisDeux() = assertEquals("6,28318530718", sci { keys("2*"); pi(); equals() })

    @Test fun etiquetteDeFonction() {
        val c = Calculator().apply { keys("45"); unary(UnaryFn.Sin) }
        assertEquals("sin(45)", c.display().expression)
    }

    @Test fun deuxiemeFonction() {
        assertEquals(UnaryFn.Asin, UnaryFn.Sin.second)
        assertEquals(UnaryFn.Log2, UnaryFn.Ln.second)
        assertEquals(UnaryFn.Square, UnaryFn.Square.second)
        val c = Calculator()
        c.toggleSecond()
        assertTrue(c.second)
        c.keys("8"); c.unary(UnaryFn.Log2)
        assertFalse(c.second)
        assertEquals("3", c.display().main)
    }

    @Test fun memoire() {
        val c = Calculator()
        c.keys("5"); c.memoryAdd()
        c.keys("+3="); c.memoryAdd()
        assertEquals(BigDecimal("13"), c.memory)
        c.keys("2"); c.memorySubtract()
        assertEquals(BigDecimal("11"), c.memory)
        c.clear(); c.memoryRecall()
        assertEquals("11", c.display().main)
        assertTrue(c.display().hasMemory)
        c.memoryClear()
        assertNull(c.memory)
    }

    @Test fun aleatoire() {
        val c = Calculator(Random(42))
        c.rand()
        val v = c.currentValue()
        assertTrue(v >= BigDecimal.ZERO && v < BigDecimal.ONE)
    }

    @Test fun coller() {
        val c = Calculator()
        assertTrue(c.paste("1 250,5"))
        assertEquals("1${nb}250,5", c.display().main)
        assertFalse(c.paste("bonjour"))
        c.keys("*2=")
        assertEquals("2${nb}501", c.display().main)
    }

    @Test fun toucheEffacerChiffreParChiffre() {
        val c = Calculator().keys("12")
        c.clearKey()
        assertEquals("1", c.display().main)
        c.clearKey()
        assertEquals("AC", c.display().clearLabel)
        assertEquals("0", c.display().main)
    }

    @Test fun toucheCSurResultatDeFonction() {
        val c = Calculator().keys("9")
        c.unary(UnaryFn.Sqrt)
        assertEquals("C", c.display().clearLabel)
        c.clearKey()
        assertEquals("AC", c.display().clearLabel)
    }

    @Test fun heureDansLHistorique() {
        val c = Calculator(now = { 1234L }).keys("1+1=")
        assertEquals(1234L, c.history.first().time)
    }

    @Test fun parenthesesOuvertes() {
        val c = Calculator().keys("((2")
        assertEquals(2, c.display().openParens)
    }
}
