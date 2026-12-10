package fr.librexperia.weather.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** Mise en forme française des valeurs météo. */
object Format {
    fun temp(celsius: Double, unit: TemperatureUnit): Int = when (unit) {
        TemperatureUnit.Celsius -> celsius.roundToInt()
        TemperatureUnit.Fahrenheit -> (celsius * 9.0 / 5.0 + 32.0).roundToInt()
    }

    /** « 7° », avec le vrai signe moins typographique. */
    fun deg(celsius: Double, unit: TemperatureUnit): String = minus(temp(celsius, unit)) + "°"

    private fun minus(v: Int): String = if (v < 0) "−${-v}" else v.toString()

    fun hour(t: LocalDateTime): String = "${t.hour} h"

    fun clock(t: LocalDateTime): String = "%02d:%02d".format(t.hour, t.minute)

    fun shortDay(date: LocalDate, today: LocalDate): String = if (date.isEqual(today)) "Auj." else {
        when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> "Lun."
            DayOfWeek.TUESDAY -> "Mar."
            DayOfWeek.WEDNESDAY -> "Mer."
            DayOfWeek.THURSDAY -> "Jeu."
            DayOfWeek.FRIDAY -> "Ven."
            DayOfWeek.SATURDAY -> "Sam."
            DayOfWeek.SUNDAY -> "Dim."
        }
    }

    fun longDay(date: LocalDate): String = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "lundi"
        DayOfWeek.TUESDAY -> "mardi"
        DayOfWeek.WEDNESDAY -> "mercredi"
        DayOfWeek.THURSDAY -> "jeudi"
        DayOfWeek.FRIDAY -> "vendredi"
        DayOfWeek.SATURDAY -> "samedi"
        DayOfWeek.SUNDAY -> "dimanche"
    }

    /** Direction du vent en toutes lettres (« Nord-Est »). */
    fun windDirection(degrees: Double): String {
        val names = listOf("Nord", "Nord-Est", "Est", "Sud-Est", "Sud", "Sud-Ouest", "Ouest", "Nord-Ouest")
        val idx = (((degrees % 360) + 360) % 360 / 45.0).roundToInt() % 8
        return names[idx]
    }

    fun uvLabel(uv: Double): String = when {
        uv < 3 -> "Faible"
        uv < 6 -> "Modéré"
        uv < 8 -> "Élevé"
        uv < 11 -> "Très élevé"
        else -> "Extrême"
    }

    /**
     * Résumé de la journée affiché en tête des prévisions horaires, par exemple
     * « Ciel dégagé jusqu'à 14 h, nuages ensuite. Rafales jusqu'à 25 km/h. »
     */
    fun summary(forecast: Forecast): String {
        val hours = forecast.nextHours(12)
        if (hours.isEmpty()) return WeatherCodes.label(forecast.current.code, forecast.current.isDay) + "."
        val first = WeatherCodes.group(hours.first().code)
        val change = hours.indexOfFirst { WeatherCodes.group(it.code) != first }
        val sentence = if (change <= 0) {
            WeatherCodes.groupLabel(first) + " pour les prochaines heures."
        } else {
            WeatherCodes.groupLabel(first) + " jusqu'à " + hour(hours[change].time) + ", " +
                WeatherCodes.groupLater(WeatherCodes.group(hours[change].code)) + "."
        }
        val gusts = forecast.current.windGusts.roundToInt()
        return if (gusts >= 20) "$sentence Rafales jusqu'à $gusts km/h." else sentence
    }

    /** Libellé de l'indice européen de qualité de l'air (échelle de l'AEE). */
    fun aqiLabel(aqi: Int): String = when {
        aqi <= 20 -> "Bon"
        aqi <= 40 -> "Correct"
        aqi <= 60 -> "Moyen"
        aqi <= 80 -> "Médiocre"
        aqi <= 100 -> "Très mauvais"
        else -> "Extrêmement mauvais"
    }

    fun aqiAdvice(aqi: Int): String = when {
        aqi <= 40 -> "Qualité de l'air satisfaisante pour tous."
        aqi <= 60 -> "Les personnes sensibles peuvent ressentir une gêne."
        aqi <= 80 -> "Limitez les efforts prolongés en extérieur si vous êtes sensible."
        else -> "Évitez les efforts en extérieur."
    }

    /** Visibilité : « 12 km », « 800 m ». */
    fun visibility(meters: Double): String = when {
        meters >= 10_000 -> "${(meters / 1000).roundToInt()} km"
        meters >= 1_000 -> "%.1f km".format(java.util.Locale.FRANCE, meters / 1000)
        else -> "${meters.roundToInt()} m"
    }

    fun visibilityNote(meters: Double): String = when {
        meters >= 10_000 -> "Visibilité parfaite."
        meters >= 4_000 -> "Bonne visibilité."
        meters >= 1_000 -> "Visibilité réduite."
        else -> "Brouillard : visibilité très faible."
    }

    fun pressure(hpa: Double): String = "${hpa.roundToInt()} hPa"

    fun pressureNote(hpa: Double): String = when {
        hpa < 1000 -> "Basse pression : temps souvent perturbé."
        hpa > 1022 -> "Haute pression : temps souvent stable."
        else -> "Pression normale."
    }

    /** « 8 h 17 min » de jour. */
    fun duration(seconds: Double): String {
        val total = (seconds / 60).roundToInt()
        return "${total / 60} h ${"%02d".format(total % 60)} min"
    }

    /**
     * Texte de la carte « Pluie dans l'heure », ou null s'il ne pleut pas
     * et qu'aucune pluie n'est prévue dans les deux heures.
     */
    fun nextRain(quarters: List<QuarterPoint>, threshold: Double = 0.05): String? {
        if (quarters.isEmpty()) return null
        val wet = quarters.map { it.precipitation >= threshold }
        if (wet.none { it }) return null
        return if (wet.first()) {
            val stop = wet.indexOfFirst { !it }
            if (stop < 0) "Pluie pour les deux prochaines heures." else "Fin de la pluie vers ${quarterTime(quarters[stop].time)}."
        } else {
            val start = wet.indexOfFirst { it }
            "Pluie prévue vers ${quarterTime(quarters[start].time)}."
        }
    }

    private fun quarterTime(t: LocalDateTime): String = if (t.minute == 0) "${t.hour} h" else "${t.hour} h ${"%02d".format(t.minute)}"

    /** Âge du dernier relevé : « à l'instant », « il y a 12 min », « à 14:05 ». */
    fun updated(fetchedAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val minutes = ((nowMillis - fetchedAtMillis) / 60_000).toInt()
        return when {
            minutes < 1 -> "à l'instant"
            minutes < 60 -> "il y a $minutes min"
            else -> {
                val t = java.time.Instant.ofEpochMilli(fetchedAtMillis).atZone(java.time.ZoneId.systemDefault())
                "à %02d:%02d".format(t.hour, t.minute)
            }
        }
    }
}
