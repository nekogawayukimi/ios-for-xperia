package fr.librexperia.calculator.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class CalcFormatTest {
    private val nb = CalcFormat.GROUP

    @Test fun zero() = assertEquals("0", CalcFormat.value(BigDecimal("0.000")))
    @Test fun milliers() = assertEquals("1${nb}234${nb}567", CalcFormat.value(BigDecimal(1234567)))
    @Test fun negatif() = assertEquals("-1${nb}000,5", CalcFormat.value(BigDecimal("-1000.5")))
    @Test fun arrondi() = assertEquals("3,14159", CalcFormat.value(BigDecimal("3.14159265"), 6))
    @Test fun tresGrand() = assertEquals("1,5e20", CalcFormat.value(BigDecimal("1.5e20")))
    @Test fun tresPetit() = assertEquals("2,5e-10", CalcFormat.value(BigDecimal("0.00000000025")))
    @Test fun saisie() = assertEquals("12${nb}345,", CalcFormat.typed("12345."))
    @Test fun saisieNegative() = assertEquals("-0,05", CalcFormat.typed("-0.05"))
    @Test fun lireFrancais() = assertEquals(BigDecimal("1250.5"), CalcFormat.parse("1 250,5"))
    @Test fun lireAnglais() = assertEquals(BigDecimal("1250.5"), CalcFormat.parse("1,250.5"))
    @Test fun lireAllemand() = assertEquals(BigDecimal("1250.5"), CalcFormat.parse("1.250,5"))
    @Test fun lireInvalide() = assertNull(CalcFormat.parse("abc"))
}
