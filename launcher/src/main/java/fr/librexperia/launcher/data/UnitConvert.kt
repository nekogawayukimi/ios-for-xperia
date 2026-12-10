package fr.librexperia.launcher.data

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Conversions simples tapées dans la recherche : « 10 km en miles », « 20 °C en F »,
 * « 3,5 kg en lb », « 2 h en min ». Aucune donnée réseau (pas de devises).
 */
object UnitConvert {
    private class Unit(val names: List<String>, val dim: String, val toBase: (Double) -> Double, val fromBase: (Double) -> Double, val label: String)

    private fun linear(names: List<String>, dim: String, factor: Double, label: String) =
        Unit(names, dim, { it * factor }, { it / factor }, label)

    private val units = listOf(
        linear(listOf("mm", "millimetre", "millimetres", "millimètre", "millimètres"), "len", 0.001, "mm"),
        linear(listOf("cm", "centimetre", "centimetres", "centimètre", "centimètres"), "len", 0.01, "cm"),
        linear(listOf("m", "metre", "metres", "mètre", "mètres"), "len", 1.0, "m"),
        linear(listOf("km", "kilometre", "kilometres", "kilomètre", "kilomètres"), "len", 1000.0, "km"),
        linear(listOf("in", "pouce", "pouces", "inch", "inches", "\""), "len", 0.0254, "po"),
        linear(listOf("ft", "pied", "pieds", "feet", "foot"), "len", 0.3048, "pi"),
        linear(listOf("yd", "yard", "yards"), "len", 0.9144, "yd"),
        linear(listOf("mi", "mile", "miles"), "len", 1609.344, "mi"),
        linear(listOf("mg", "milligramme", "milligrammes"), "mass", 0.000001, "mg"),
        linear(listOf("g", "gramme", "grammes"), "mass", 0.001, "g"),
        linear(listOf("kg", "kilo", "kilos", "kilogramme", "kilogrammes"), "mass", 1.0, "kg"),
        linear(listOf("t", "tonne", "tonnes"), "mass", 1000.0, "t"),
        linear(listOf("lb", "lbs", "livre", "livres", "pound", "pounds"), "mass", 0.45359237, "lb"),
        linear(listOf("oz", "once", "onces", "ounce", "ounces"), "mass", 0.028349523125, "oz"),
        linear(listOf("ml", "millilitre", "millilitres"), "vol", 0.001, "mL"),
        linear(listOf("cl", "centilitre", "centilitres"), "vol", 0.01, "cL"),
        linear(listOf("l", "litre", "litres"), "vol", 1.0, "L"),
        linear(listOf("gal", "gallon", "gallons"), "vol", 3.785411784, "gal"),
        linear(listOf("s", "sec", "seconde", "secondes"), "time", 1.0, "s"),
        linear(listOf("min", "minute", "minutes"), "time", 60.0, "min"),
        linear(listOf("h", "heure", "heures"), "time", 3600.0, "h"),
        linear(listOf("j", "jour", "jours", "day", "days"), "time", 86400.0, "j"),
        linear(listOf("km/h", "kmh"), "speed", 1 / 3.6, "km/h"),
        linear(listOf("m/s"), "speed", 1.0, "m/s"),
        linear(listOf("mph"), "speed", 0.44704, "mph"),
        Unit(listOf("c", "°c", "celsius"), "temp", { it }, { it }, "°C"),
        Unit(listOf("f", "°f", "fahrenheit"), "temp", { (it - 32) * 5 / 9 }, { it * 9 / 5 + 32 }, "°F"),
        Unit(listOf("k", "kelvin"), "temp", { it - 273.15 }, { it + 273.15 }, "K"),
    )

    private fun find(name: String): Unit? {
        val n = name.trim().lowercase(Locale.FRENCH).replace(" ", "").removePrefix("degrés").removePrefix("degres").removePrefix("degré")
        return units.firstOrNull { u -> u.names.any { it == n } }
    }

    private val pattern = Regex("""^\s*(-?[0-9]+(?:[.,][0-9]+)?)\s*(.+?)\s+(?:en|in|to|vers|=)\s+(.+?)\s*$""", RegexOption.IGNORE_CASE)

    /** Résultat lisible (« 10 km = 6,214 mi »), ou null si la saisie n'est pas une conversion. */
    fun convert(query: String): String? {
        val m = pattern.matchEntire(query) ?: return null
        val value = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val from = find(m.groupValues[2]) ?: return null
        val to = find(m.groupValues[3]) ?: return null
        if (from.dim != to.dim) return null
        val result = to.fromBase(from.toBase(value))
        return "${format(value)} ${from.label} = ${format(result)} ${to.label}"
    }

    fun format(v: Double): String {
        val f = DecimalFormat("#,##0.###", DecimalFormatSymbols(Locale.FRENCH))
        return f.format(v).replace(' ', ' ').replace(' ', ' ')
    }
}
