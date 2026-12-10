package fr.librexperia.weather.data

import java.time.LocalDate
import java.time.LocalDateTime

/** Une ville suivie (ou la position actuelle, [isCurrentLocation]). */
data class Place(
    val id: String,
    val name: String,
    val region: String? = null,
    val country: String? = null,
    val latitude: Double,
    val longitude: Double,
    val isCurrentLocation: Boolean = false,
) {
    /** Libellé secondaire : région et pays, quand ils existent. */
    val detail: String
        get() = listOfNotNull(region?.takeIf { it.isNotBlank() && it != name }, country?.takeIf { it.isNotBlank() }).joinToString(", ")

    companion object {
        const val CURRENT_ID = "current"
    }
}

data class CurrentWeather(
    val time: LocalDateTime,
    val temperature: Double,
    val apparentTemperature: Double,
    val code: Int,
    val isDay: Boolean,
    val windSpeed: Double,
    val windDirection: Double,
    val windGusts: Double,
    val humidity: Int,
    val precipitation: Double,
)

data class HourPoint(
    val time: LocalDateTime,
    val temperature: Double,
    val code: Int,
    val isDay: Boolean,
    val precipitationProbability: Int?,
)

data class DayPoint(
    val date: LocalDate,
    val code: Int,
    val max: Double,
    val min: Double,
    val sunrise: LocalDateTime?,
    val sunset: LocalDateTime?,
    val uvIndexMax: Double?,
    val precipitationSum: Double?,
    val precipitationProbability: Int?,
)

/** Prévisions d'un lieu. Les heures sont dans le fuseau du lieu ([utcOffsetSeconds]). */
data class Forecast(
    val fetchedAtMillis: Long,
    val timezone: String,
    val utcOffsetSeconds: Int,
    val current: CurrentWeather,
    val hourly: List<HourPoint>,
    val daily: List<DayPoint>,
) {
    val today: DayPoint? get() = daily.firstOrNull { it.date == current.time.toLocalDate() } ?: daily.firstOrNull()

    /** Les [count] prochaines heures à partir de l'heure en cours. */
    fun nextHours(count: Int = 24): List<HourPoint> {
        val start = current.time.withMinute(0).withSecond(0).withNano(0)
        return hourly.filter { !it.time.isBefore(start) }.take(count)
    }
}

/** Unité d'affichage des températures (les données sont toujours en °C). */
enum class TemperatureUnit { Celsius, Fahrenheit }
