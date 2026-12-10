package fr.librexperia.weather.data

import kotlin.math.roundToInt

/** Une alerte météo à notifier. [key] évite les doublons d'un passage à l'autre. */
data class WeatherAlert(val key: String, val title: String, val text: String)

/**
 * Détection locale des phénomènes marquants des prochaines 24 heures
 * (Open-Meteo ne diffuse pas les vigilances officielles).
 */
object Alerts {
    fun detect(place: Place, forecast: Forecast): List<WeatherAlert> {
        val alerts = mutableListOf<WeatherAlert>()
        val day = forecast.current.time.toLocalDate().toString()
        val hours = forecast.nextHours(24)

        hours.firstOrNull { WeatherCodes.isSevere(it.code) }?.let { h ->
            val what = WeatherCodes.label(h.code, h.isDay)
            val group = WeatherCodes.group(h.code)
            val start = if (h == hours.first()) "en ce moment" else "vers " + Format.hour(h.time)
            alerts += WeatherAlert(
                key = "${place.id}|$day|code$group",
                title = "$what à ${place.name}",
                text = "$what prévu${if (what.endsWith("s")) "s" else ""} $start.",
            )
        }

        val gusts = forecast.current.windGusts.roundToInt()
        if (gusts >= 70) {
            alerts += WeatherAlert(
                key = "${place.id}|$day|wind",
                title = "Vent violent à ${place.name}",
                text = "Rafales jusqu'à $gusts km/h.",
            )
        }

        forecast.today?.let { today ->
            if (today.max >= 35.0) {
                alerts += WeatherAlert(
                    key = "${place.id}|$day|heat",
                    title = "Forte chaleur à ${place.name}",
                    text = "Jusqu'à ${today.max.roundToInt()}° aujourd'hui. Pensez à vous hydrater.",
                )
            }
            if (today.min <= -10.0) {
                alerts += WeatherAlert(
                    key = "${place.id}|$day|cold",
                    title = "Grand froid à ${place.name}",
                    text = "Jusqu'à ${today.min.roundToInt()}° aujourd'hui.",
                )
            }
        }
        return alerts
    }
}
