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
    private const val AIR = "https://air-quality-api.open-meteo.com/v1/air-quality"

    private fun coords(latitude: Double, longitude: Double) =
        "?latitude=" + String.format(Locale.US, "%.4f", latitude) +
            "&longitude=" + String.format(Locale.US, "%.4f", longitude)

    fun forecastUrl(latitude: Double, longitude: Double): String =
        FORECAST + coords(latitude, longitude) +
            "&current=temperature_2m,apparent_temperature,weather_code,is_day,wind_speed_10m,wind_direction_10m," +
            "wind_gusts_10m,relative_humidity_2m,precipitation,pressure_msl,dew_point_2m,visibility,cloud_cover" +
            "&hourly=temperature_2m,weather_code,is_day,precipitation_probability" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max," +
            "precipitation_sum,precipitation_probability_max,wind_gusts_10m_max,daylight_duration" +
            "&minutely_15=precipitation&forecast_minutely_15=10" +
            "&timezone=auto&forecast_days=10&wind_speed_unit=kmh"

    fun airQualityUrl(latitude: Double, longitude: Double): String =
        AIR + coords(latitude, longitude) + "&current=european_aqi,pm2_5,pm10,nitrogen_dioxide,ozone&timezone=auto"

    /** Indice européen de qualité de l'air, ou null si la réponse ne le contient pas. */
    fun parseAirQuality(json: String): AirQuality? {
        val c = JSONObject(json).optJSONObject("current") ?: return null
        val aqi = c.optDoubleOrNull("european_aqi") ?: return null
        return AirQuality(
            europeanAqi = aqi.toInt(),
            pm25 = c.optDoubleOrNull("pm2_5"),
            pm10 = c.optDoubleOrNull("pm10"),
            no2 = c.optDoubleOrNull("nitrogen_dioxide"),
            ozone = c.optDoubleOrNull("ozone"),
        )
    }

    fun geocodingUrl(query: String): String =
        GEOCODING + "?name=" + URLEncoder.encode(query.trim(), "UTF-8") + "&count=15&language=fr&format=json"

    fun parseForecast(json: String, fetchedAtMillis: Long, airJson: String? = null): Forecast {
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
            pressure = c.optDoubleOrNull("pressure_msl"),
            dewPoint = c.optDoubleOrNull("dew_point_2m"),
            visibility = c.optDoubleOrNull("visibility"),
            cloudCover = c.optDoubleOrNull("cloud_cover")?.toInt(),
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
            val gusts = d.optJSONArray("wind_gusts_10m_max")
            val daylight = d.optJSONArray("daylight_duration")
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
                    windGustsMax = gusts?.doubleAt(i),
                    daylightSeconds = daylight?.doubleAt(i),
                )
            }
        }

        val quarters = mutableListOf<QuarterPoint>()
        root.optJSONObject("minutely_15")?.let { m ->
            val times = m.getJSONArray("time")
            val precip = m.optJSONArray("precipitation")
            for (i in 0 until times.length()) {
                quarters += QuarterPoint(parseTime(times.getString(i)), precip?.doubleAt(i) ?: 0.0)
            }
        }

        val air = airJson?.let { runCatching { parseAirQuality(it) }.getOrNull() }

        return Forecast(
            fetchedAtMillis = fetchedAtMillis,
            timezone = root.optString("timezone", "GMT"),
            utcOffsetSeconds = root.optInt("utc_offset_seconds", 0),
            current = current,
            hourly = hourly,
            daily = daily,
            quarters = quarters,
            airQuality = air,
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
