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
}
