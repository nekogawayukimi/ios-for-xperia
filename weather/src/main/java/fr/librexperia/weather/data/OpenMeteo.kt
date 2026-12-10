package fr.librexperia.weather.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/**
 * Accès à l'API Open-Meteo (gratuite et sans clé pour un usage non commercial).
 * Les fonctions de lecture sont pures pour pouvoir être testées hors d'Android.
 */
object OpenMeteo {
    private const val FORECAST = "https://api.open-meteo.com/v1/forecast"
    private const val GEOCODING = "https://geocoding-api.open-meteo.com/v1/search"

    fun forecastUrl(latitude: Double, longitude: Double): String =
        FORECAST +
            "?latitude=" + String.format(Locale.US, "%.4f", latitude) +
            "&longitude=" + String.format(Locale.US, "%.4f", longitude) +
            "&current=temperature_2m,apparent_temperature,weather_code,is_day,wind_speed_10m,wind_direction_10m," +
            "wind_gusts_10m,relative_humidity_2m,precipitation" +
            "&hourly=temperature_2m,weather_code,is_day,precipitation_probability" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max," +
            "precipitation_sum,precipitation_probability_max" +
            "&timezone=auto&forecast_days=10&wind_speed_unit=kmh"

    fun geocodingUrl(query: String): String =
        GEOCODING + "?name=" + URLEncoder.encode(query.trim(), "UTF-8") + "&count=15&language=fr&format=json"

    fun parseForecast(json: String, fetchedAtMillis: Long): Forecast {
        val root = JSONObject(json)
        val c = root.getJSONObject("current")
        val current = CurrentWeather(
            time = parseTime(c.getString("time")),
            temperature = c.optDoubleOrNull("temperature_2m") ?: 0.0,
            apparentTemperature = c.optDoubleOrNull("apparent_temperature") ?: c.optDoubleOrNull("temperature_2m") ?: 0.0,
            code = c.optInt("weather_code", 3),
            isDay = c.optInt("is_day", 1) == 1,
            windSpeed = c.optDoubleOrNull("wind_speed_10m") ?: 0.0,
            windDirection = c.optDoubleOrNull("wind_direction_10m") ?: 0.0,
            windGusts = c.optDoubleOrNull("wind_gusts_10m") ?: 0.0,
            humidity = c.optInt("relative_humidity_2m", 0),
            precipitation = c.optDoubleOrNull("precipitation") ?: 0.0,
        )

        val hourly = mutableListOf<HourPoint>()
        root.optJSONObject("hourly")?.let { h ->
            val times = h.getJSONArray("time")
            val temps = h.optJSONArray("temperature_2m")
            val codes = h.optJSONArray("weather_code")
            val days = h.optJSONArray("is_day")
            val probs = h.optJSONArray("precipitation_probability")
            for (i in 0 until times.length()) {
                val t = temps?.doubleAt(i) ?: continue
                hourly += HourPoint(
                    time = parseTime(times.getString(i)),
                    temperature = t,
                    code = codes?.intAt(i) ?: 3,
                    isDay = (days?.intAt(i) ?: 1) == 1,
                    precipitationProbability = probs?.intAt(i),
                )
            }
        }

        val daily = mutableListOf<DayPoint>()
        root.optJSONObject("daily")?.let { d ->
            val times = d.getJSONArray("time")
            val codes = d.optJSONArray("weather_code")
            val max = d.optJSONArray("temperature_2m_max")
            val min = d.optJSONArray("temperature_2m_min")
            val rise = d.optJSONArray("sunrise")
            val set = d.optJSONArray("sunset")
            val uv = d.optJSONArray("uv_index_max")
            val sum = d.optJSONArray("precipitation_sum")
            val prob = d.optJSONArray("precipitation_probability_max")
            for (i in 0 until times.length()) {
                val hi = max?.doubleAt(i) ?: continue
                val lo = min?.doubleAt(i) ?: continue
                daily += DayPoint(
                    date = LocalDate.parse(times.getString(i)),
                    code = codes?.intAt(i) ?: 3,
                    max = hi,
                    min = lo,
                    sunrise = rise?.stringAt(i)?.let(::parseTime),
                    sunset = set?.stringAt(i)?.let(::parseTime),
                    uvIndexMax = uv?.doubleAt(i),
                    precipitationSum = sum?.doubleAt(i),
                    precipitationProbability = prob?.intAt(i),
                )
            }
        }

        return Forecast(
            fetchedAtMillis = fetchedAtMillis,
            timezone = root.optString("timezone", "GMT"),
            utcOffsetSeconds = root.optInt("utc_offset_seconds", 0),
            current = current,
            hourly = hourly,
            daily = daily,
        )
    }

    fun parseGeocoding(json: String): List<Place> {
        val results = JSONObject(json).optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until results.length()) {
                val r = results.getJSONObject(i)
                add(
                    Place(
                        id = "geo:" + r.optLong("id", (r.optDouble("latitude") * 1000).toLong()),
                        name = r.optString("name"),
                        region = r.optStringOrNull("admin1"),
                        country = r.optStringOrNull("country"),
                        latitude = r.getDouble("latitude"),
                        longitude = r.getDouble("longitude"),
                    ),
                )
            }
        }
    }

    /** Heures ISO locales renvoyées par l'API (« 2026-12-10T14:00 »). */
    fun parseTime(s: String): LocalDateTime = LocalDateTime.parse(if (s.length == 16) "$s:00" else s)

    private fun JSONObject.optDoubleOrNull(key: String): Double? =
        if (!has(key) || isNull(key)) null else optDouble(key).takeUnless { it.isNaN() }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun JSONArray.doubleAt(i: Int): Double? =
        if (i >= length() || isNull(i)) null else optDouble(i).takeUnless { it.isNaN() }

    private fun JSONArray.intAt(i: Int): Int? = doubleAt(i)?.toInt()

    private fun JSONArray.stringAt(i: Int): String? =
        if (i >= length() || isNull(i)) null else optString(i).takeIf { it.isNotBlank() }
}
