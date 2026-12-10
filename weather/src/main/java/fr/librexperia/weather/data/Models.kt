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
    val pressure: Double? = null,
    val dewPoint: Double? = null,
    /** Visibilité en mètres. */
    val visibility: Double? = null,
    val cloudCover: Int? = null,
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
    val windGustsMax: Double? = null,
    /** Durée du jour en secondes. */
    val daylightSeconds: Double? = null,
)

/** Précipitations par quart d'heure (pluie dans l'heure). */
data class QuarterPoint(val time: LocalDateTime, val precipitation: Double)

/** Qualité de l'air (indice européen et polluants en µg/m³). */
data class AirQuality(
    val europeanAqi: Int,
    val pm25: Double?,
    val pm10: Double?,
    val no2: Double?,
    val ozone: Double?,
)

/** Prévisions d'un lieu. Les heures sont dans le fuseau du lieu ([utcOffsetSeconds]). */
data class Forecast(
    val fetchedAtMillis: Long,
    val timezone: String,
    val utcOffsetSeconds: Int,
    val current: CurrentWeather,
    val hourly: List<HourPoint>,
    val daily: List<DayPoint>,
    val quarters: List<QuarterPoint> = emptyList(),
    val airQuality: AirQuality? = null,
) {
    val today: DayPoint? get() = daily.firstOrNull { it.date == current.time.toLocalDate() } ?: daily.firstOrNull()

    /** Les [count] prochaines heures à partir de l'heure en cours. */
    fun nextHours(count: Int = 24): List<HourPoint> {
        val start = current.time.withMinute(0).withSecond(0).withNano(0)
        return hourly.filter { !it.time.isBefore(start) }.take(count)
    }

    /** Heures d'une journée donnée (pour le détail d'un jour). */
    fun hoursOf(date: java.time.LocalDate): List<HourPoint> = hourly.filter { it.time.toLocalDate() == date }

    /** Les quarts d'heure à venir (2 heures au plus). */
    fun nextQuarters(): List<QuarterPoint> {
        val now = current.time.minusMinutes(14)
        return quarters.filter { it.time.isAfter(now) }.take(8)
    }
}

/** Unité d'affichage des températures (les données sont toujours en °C). */
enum class TemperatureUnit { Celsius, Fahrenheit }
