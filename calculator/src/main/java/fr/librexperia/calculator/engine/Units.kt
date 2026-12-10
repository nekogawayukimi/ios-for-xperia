package fr.librexperia.calculator.engine

import java.math.BigDecimal

/** Catégories de la conversion d'unités. */
enum class UnitCategory(val label: String) {
    Length("Longueur"),
    Mass("Masse"),
    Temperature("Température"),
    Volume("Volume"),
    Area("Surface"),
    Speed("Vitesse"),
    Time("Durée"),
    Data("Données"),
    Energy("Énergie"),
    Pressure("Pression"),
    Power("Puissance"),
    Angle("Angle"),
    Currency("Devises"),
}

/**
 * Unité : valeur dans l'unité de base = valeur × [factor] + [offset]
 * (l'offset ne sert qu'aux températures).
 */
data class MeasureUnit(
    val id: String,
    val name: String,
    val symbol: String,
    val category: UnitCategory,
    val factor: BigDecimal,
    val offset: BigDecimal = BigDecimal.ZERO,
)

object Units {
    private fun u(cat: UnitCategory, id: String, name: String, symbol: String, factor: String, offset: String = "0") =
        MeasureUnit(id, name, symbol, cat, BigDecimal(factor), BigDecimal(offset))

    private val NINTH5 = BigDecimal(5).divide(BigDecimal(9), CalcMath.MC)

    /** Unités fixes ; les devises sont ajoutées avec les taux du jour. */
    val fixed: List<MeasureUnit> = listOf(
        // Longueur (base : mètre)
        u(UnitCategory.Length, "mm", "Millimètre", "mm", "0.001"),
        u(UnitCategory.Length, "cm", "Centimètre", "cm", "0.01"),
        u(UnitCategory.Length, "m", "Mètre", "m", "1"),
        u(UnitCategory.Length, "km", "Kilomètre", "km", "1000"),
        u(UnitCategory.Length, "in", "Pouce", "po", "0.0254"),
        u(UnitCategory.Length, "ft", "Pied", "pi", "0.3048"),
        u(UnitCategory.Length, "yd", "Yard", "yd", "0.9144"),
        u(UnitCategory.Length, "mi", "Mile", "mi", "1609.344"),
        u(UnitCategory.Length, "nmi", "Mille marin", "M", "1852"),
        // Masse (base : kilogramme)
        u(UnitCategory.Mass, "mg", "Milligramme", "mg", "0.000001"),
        u(UnitCategory.Mass, "g", "Gramme", "g", "0.001"),
        u(UnitCategory.Mass, "kg", "Kilogramme", "kg", "1"),
        u(UnitCategory.Mass, "t", "Tonne", "t", "1000"),
        u(UnitCategory.Mass, "oz", "Once", "oz", "0.028349523125"),
        u(UnitCategory.Mass, "lb", "Livre (lb)", "lb", "0.45359237"),
        u(UnitCategory.Mass, "st", "Stone", "st", "6.35029318"),
        u(UnitCategory.Mass, "ct", "Carat", "ct", "0.0002"),
        // Température (base : kelvin)
        u(UnitCategory.Temperature, "c", "Degré Celsius", "°C", "1", "273.15"),
        MeasureUnit("f", "Degré Fahrenheit", "°F", UnitCategory.Temperature, NINTH5, BigDecimal("459.67").multiply(NINTH5, CalcMath.MC)),
        u(UnitCategory.Temperature, "k", "Kelvin", "K", "1"),
        // Volume (base : litre)
        u(UnitCategory.Volume, "ml", "Millilitre", "ml", "0.001"),
        u(UnitCategory.Volume, "cl", "Centilitre", "cl", "0.01"),
        u(UnitCategory.Volume, "l", "Litre", "l", "1"),
        u(UnitCategory.Volume, "m3", "Mètre cube", "m³", "1000"),
        u(UnitCategory.Volume, "tsp", "Cuillère à café", "c. à c.", "0.005"),
        u(UnitCategory.Volume, "tbsp", "Cuillère à soupe", "c. à s.", "0.015"),
        u(UnitCategory.Volume, "cup", "Tasse (US)", "tasse", "0.2365882365"),
        u(UnitCategory.Volume, "floz", "Once liquide (US)", "fl oz", "0.0295735295625"),
        u(UnitCategory.Volume, "gal", "Gallon (US)", "gal", "3.785411784"),
        u(UnitCategory.Volume, "galuk", "Gallon (UK)", "gal UK", "4.54609"),
        // Surface (base : mètre carré)
        u(UnitCategory.Area, "cm2", "Centimètre carré", "cm²", "0.0001"),
        u(UnitCategory.Area, "m2", "Mètre carré", "m²", "1"),
        u(UnitCategory.Area, "a", "Are", "a", "100"),
        u(UnitCategory.Area, "ha", "Hectare", "ha", "10000"),
        u(UnitCategory.Area, "km2", "Kilomètre carré", "km²", "1000000"),
        u(UnitCategory.Area, "ft2", "Pied carré", "pi²", "0.09290304"),
        u(UnitCategory.Area, "ac", "Acre", "ac", "4046.8564224"),
        u(UnitCategory.Area, "mi2", "Mile carré", "mi²", "2589988.110336"),
        // Vitesse (base : mètre par seconde)
        u(UnitCategory.Speed, "mps", "Mètre par seconde", "m/s", "1"),
        u(UnitCategory.Speed, "kmh", "Kilomètre par heure", "km/h", "0.27777777777777777778"),
        u(UnitCategory.Speed, "mph", "Mile par heure", "mi/h", "0.44704"),
        u(UnitCategory.Speed, "kn", "Nœud", "nd", "0.51444444444444444444"),
        // Durée (base : seconde)
        u(UnitCategory.Time, "ms", "Milliseconde", "ms", "0.001"),
        u(UnitCategory.Time, "s", "Seconde", "s", "1"),
        u(UnitCategory.Time, "min", "Minute", "min", "60"),
        u(UnitCategory.Time, "h", "Heure", "h", "3600"),
        u(UnitCategory.Time, "d", "Jour", "j", "86400"),
        u(UnitCategory.Time, "wk", "Semaine", "sem.", "604800"),
        u(UnitCategory.Time, "yr", "Année (365 j)", "an", "31536000"),
        // Données (base : octet)
        u(UnitCategory.Data, "bit", "Bit", "bit", "0.125"),
        u(UnitCategory.Data, "B", "Octet", "o", "1"),
        u(UnitCategory.Data, "kB", "Kilooctet", "ko", "1000"),
        u(UnitCategory.Data, "MB", "Mégaoctet", "Mo", "1000000"),
        u(UnitCategory.Data, "GB", "Gigaoctet", "Go", "1000000000"),
        u(UnitCategory.Data, "TB", "Téraoctet", "To", "1000000000000"),
        u(UnitCategory.Data, "KiB", "Kibioctet", "Kio", "1024"),
        u(UnitCategory.Data, "MiB", "Mébioctet", "Mio", "1048576"),
        u(UnitCategory.Data, "GiB", "Gibioctet", "Gio", "1073741824"),
        // Énergie (base : joule)
        u(UnitCategory.Energy, "J", "Joule", "J", "1"),
        u(UnitCategory.Energy, "kJ", "Kilojoule", "kJ", "1000"),
        u(UnitCategory.Energy, "cal", "Calorie", "cal", "4.184"),
        u(UnitCategory.Energy, "kcal", "Kilocalorie", "kcal", "4184"),
        u(UnitCategory.Energy, "Wh", "Wattheure", "Wh", "3600"),
        u(UnitCategory.Energy, "kWh", "Kilowattheure", "kWh", "3600000"),
        // Pression (base : pascal)
        u(UnitCategory.Pressure, "Pa", "Pascal", "Pa", "1"),
        u(UnitCategory.Pressure, "hPa", "Hectopascal", "hPa", "100"),
        u(UnitCategory.Pressure, "bar", "Bar", "bar", "100000"),
        u(UnitCategory.Pressure, "atm", "Atmosphère", "atm", "101325"),
        u(UnitCategory.Pressure, "psi", "Livre par pouce carré", "psi", "6894.757293168"),
        u(UnitCategory.Pressure, "mmHg", "Millimètre de mercure", "mmHg", "133.322387415"),
        // Puissance (base : watt)
        u(UnitCategory.Power, "W", "Watt", "W", "1"),
        u(UnitCategory.Power, "kW", "Kilowatt", "kW", "1000"),
        u(UnitCategory.Power, "ch", "Cheval-vapeur", "ch", "735.49875"),
        u(UnitCategory.Power, "hp", "Horsepower", "hp", "745.69987158227022"),
        // Angle (base : degré)
        u(UnitCategory.Angle, "deg", "Degré", "°", "1"),
        u(UnitCategory.Angle, "rad", "Radian", "rad", "57.295779513082320876798"),
        u(UnitCategory.Angle, "grad", "Grade", "gon", "0.9"),
        u(UnitCategory.Angle, "turn", "Tour", "tr", "360"),
    )

    /** Devises proposées (codes ISO de la Banque centrale européenne). */
    val currencyNames: Map<String, String> = linkedMapOf(
        "EUR" to "Euro", "USD" to "Dollar américain", "GBP" to "Livre sterling", "CHF" to "Franc suisse",
        "JPY" to "Yen", "CAD" to "Dollar canadien", "AUD" to "Dollar australien", "CNY" to "Yuan",
        "SEK" to "Couronne suédoise", "NOK" to "Couronne norvégienne", "DKK" to "Couronne danoise",
        "PLN" to "Zloty", "CZK" to "Couronne tchèque", "HUF" to "Forint", "RON" to "Leu roumain",
        "TRY" to "Livre turque", "INR" to "Roupie indienne", "BRL" to "Réal", "MXN" to "Peso mexicain",
        "ZAR" to "Rand", "KRW" to "Won", "SGD" to "Dollar de Singapour", "HKD" to "Dollar de Hong Kong",
        "NZD" to "Dollar néo-zélandais", "ILS" to "Shekel", "THB" to "Baht", "IDR" to "Roupie indonésienne",
        "MYR" to "Ringgit", "PHP" to "Peso philippin", "ISK" to "Couronne islandaise",
    )

    /**
     * Unités de devises à partir de taux « 1 EUR = rate × devise » (base : euro).
     * Les devises sans taux sont ignorées.
     */
    fun currencies(rates: Map<String, BigDecimal>): List<MeasureUnit> =
        currencyNames.mapNotNull { (code, name) ->
            val rate = if (code == "EUR") BigDecimal.ONE else rates[code]?.takeIf { it.signum() > 0 } ?: return@mapNotNull null
            MeasureUnit(code, name, code, UnitCategory.Currency, BigDecimal.ONE.divide(rate, CalcMath.MC))
        }

    fun of(category: UnitCategory, currencies: List<MeasureUnit> = emptyList()): List<MeasureUnit> =
        if (category == UnitCategory.Currency) currencies else fixed.filter { it.category == category }

    fun byId(id: String, currencies: List<MeasureUnit> = emptyList()): MeasureUnit? =
        fixed.firstOrNull { it.id == id } ?: currencies.firstOrNull { it.id == id }

    /** Paire par défaut de chaque catégorie. */
    fun defaults(category: UnitCategory): Pair<String, String> = when (category) {
        UnitCategory.Length -> "km" to "mi"
        UnitCategory.Mass -> "kg" to "lb"
        UnitCategory.Temperature -> "c" to "f"
        UnitCategory.Volume -> "l" to "gal"
        UnitCategory.Area -> "m2" to "ft2"
        UnitCategory.Speed -> "kmh" to "mph"
        UnitCategory.Time -> "h" to "min"
        UnitCategory.Data -> "GB" to "MB"
        UnitCategory.Energy -> "kcal" to "kJ"
        UnitCategory.Pressure -> "bar" to "psi"
        UnitCategory.Power -> "ch" to "kW"
        UnitCategory.Angle -> "deg" to "rad"
        UnitCategory.Currency -> "EUR" to "USD"
    }

    fun convert(value: BigDecimal, from: MeasureUnit, to: MeasureUnit): BigDecimal {
        require(from.category == to.category) { "catégories différentes" }
        if (from.id == to.id) return value
        val base = value.multiply(from.factor, CalcMath.MC).add(from.offset, CalcMath.MC)
        return CalcMath.clean(base.subtract(to.offset, CalcMath.MC).divide(to.factor, CalcMath.MC))
    }
}
