package fr.librexperia.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnitConvertTest {
    @Test fun kmToMiles() = assertEquals("10 km = 6,214 mi", UnitConvert.convert("10 km en miles"))
    @Test fun celsiusToFahrenheit() = assertEquals("20 °C = 68 °F", UnitConvert.convert("20 °C en F"))
    @Test fun commaDecimal() = assertEquals("3,5 kg = 7,716 lb", UnitConvert.convert("3,5 kg en lb"))
    @Test fun hoursToMinutes() = assertEquals("2 h = 120 min", UnitConvert.convert("2 h en min"))
    @Test fun mismatchedDimensions() = assertNull(UnitConvert.convert("2 kg en km"))
    @Test fun notAConversion() = assertNull(UnitConvert.convert("météo demain"))
}
