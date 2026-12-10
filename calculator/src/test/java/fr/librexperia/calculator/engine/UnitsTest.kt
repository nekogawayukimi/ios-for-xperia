package fr.librexperia.calculator.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class UnitsTest {
    private fun conv(v: String, from: String, to: String): String =
        CalcFormat.value(Units.convert(BigDecimal(v), Units.byId(from)!!, Units.byId(to)!!), 10)

    @Test fun kilometresEnMiles() = assertEquals("6,213711922", conv("10", "km", "mi"))
    @Test fun piedsEnMetres() = assertEquals("1,8288", conv("6", "ft", "m"))
    @Test fun celsiusEnFahrenheit() = assertEquals("212", conv("100", "c", "f"))
    @Test fun fahrenheitEnCelsius() = assertEquals("-40", conv("-40", "f", "c"))
    @Test fun zeroAbsolu() = assertEquals("-273,15", conv("0", "k", "c"))
    @Test fun fahrenheitEnKelvin() = assertEquals("273,15", conv("32", "f", "k"))
    @Test fun livresEnKilos() = assertEquals("0,45359237", conv("1", "lb", "kg"))
    @Test fun heuresEnMinutes() = assertEquals("90", conv("1.5", "h", "min"))
    @Test fun gibiEnMega() = assertEquals("1${CalcFormat.GROUP}073,741824", conv("1", "GiB", "MB"))
    @Test fun kmhEnMs() = assertEquals("10", conv("36", "kmh", "mps"))
    @Test fun radiansEnDegres() = assertEquals("180", conv("3.14159265358979323846", "rad", "deg"))
    @Test fun chevauxEnKw() = assertEquals("73,549875", conv("100", "ch", "kW"))
    @Test fun memeUnite() = assertEquals("5", conv("5", "m", "m"))

    @Test fun chaqueCategorieASesUnitesParDefaut() {
        for (cat in UnitCategory.entries) {
            if (cat == UnitCategory.Currency) continue
            val (a, b) = Units.defaults(cat)
            assertEquals(cat, Units.byId(a)!!.category)
            assertEquals(cat, Units.byId(b)!!.category)
        }
    }

    @Test fun identifiantsUniques() {
        val ids = Units.fixed.map { it.id } + Units.currencyNames.keys
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun devises() {
        val cur = Units.currencies(mapOf("USD" to BigDecimal("1.1"), "JPY" to BigDecimal("160")))
        assertEquals(listOf("EUR", "USD", "JPY"), cur.map { it.id })
        val usd = cur.first { it.id == "USD" }
        val eur = cur.first { it.id == "EUR" }
        val jpy = cur.first { it.id == "JPY" }
        assertEquals("110", CalcFormat.value(Units.convert(BigDecimal(100), eur, usd)))
        assertEquals("16${CalcFormat.GROUP}000", CalcFormat.value(Units.convert(BigDecimal(100), eur, jpy)))
        assertTrue(Units.of(UnitCategory.Currency, cur).size == 3)
    }
}
