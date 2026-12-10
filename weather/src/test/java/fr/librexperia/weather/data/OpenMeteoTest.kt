package fr.librexperia.weather.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class OpenMeteoTest {
    private val hours = (0 until 48).map { i -> "\"2026-12-%02dT%02d:00\"".format(10 + i / 24, i % 24) }
    private val codes = (0 until 48).map { if (it in 14..17) 3 else 0 }

    private val sample = """
        {
          "latitude": 48.86, "longitude": 2.34, "timezone": "Europe/Paris", "utc_offset_seconds": 3600,
          "current": {"time": "2026-12-10T12:30", "temperature_2m": 7.2, "apparent_temperature": 4.1,
            "weather_code": 0, "is_day": 1, "wind_speed_10m": 12.3, "wind_direction_10m": 45,
            "wind_gusts_10m": 25.4, "relative_humidity_2m": 71, "precipitation": 0.0,
            "pressure_msl": 1024.6, "dew_point_2m": 2.3, "visibility": 24140.0, "cloud_cover": 12},
          "minutely_15": {
            "time": ["2026-12-10T12:30", "2026-12-10T12:45", "2026-12-10T13:00", "2026-12-10T13:15", "2026-12-10T13:30"],
            "precipitation": [0.0, 0.0, 0.2, 0.4, null]
          },
          "hourly": {
            "time": [${hours.joinToString(",")}],
            "temperature_2m": [${(0 until 48).joinToString(",") { if (it == 20) "null" else (it % 10).toString() }}],
            "weather_code": [${codes.joinToString(",")}],
            "is_day": [${(0 until 48).joinToString(",") { if (it % 24 in 8..16) "1" else "0" }}],
            "precipitation_probability": [${(0 until 48).joinToString(",") { "10" }}]
          },
          "daily": {
            "time": ["2026-12-10", "2026-12-11"],
            "weather_code": [0, 61],
            "temperature_2m_max": [9.4, 8.0],
            "temperature_2m_min": [2.1, null],
            "sunrise": ["2026-12-10T08:36", "2026-12-11T08:37"],
            "sunset": ["2026-12-10T16:53", "2026-12-11T16:53"],
            "uv_index_max": [1.2, 0.9],
            "precipitation_sum": [0.0, 3.4],
            "precipitation_probability_max": [5, 80],
            "wind_gusts_10m_max": [31.0, 45.2],
            "daylight_duration": [29820.5, 29760.0]
          }
        }
    """.trimIndent()

    @Test
    fun parsesCurrentConditions() {
        val f = OpenMeteo.parseForecast(sample, 1000L)
        assertEquals(LocalDateTime.of(2026, 12, 10, 12, 30), f.current.time)
        assertEquals(7.2, f.current.temperature, 0.001)
        assertTrue(f.current.isDay)
        assertEquals(71, f.current.humidity)
        assertEquals("Europe/Paris", f.timezone)
        assertEquals(3600, f.utcOffsetSeconds)
        assertEquals(1000L, f.fetchedAtMillis)
    }

    @Test
    fun skipsNullValues() {
        val f = OpenMeteo.parseForecast(sample, 0L)
        assertEquals(47, f.hourly.size)
        // Le jour dont le minimum manque est ignoré.
        assertEquals(1, f.daily.size)
        assertEquals(LocalDate.of(2026, 12, 10), f.today?.date)
        assertEquals(LocalDateTime.of(2026, 12, 10, 16, 53), f.daily[0].sunset)
    }

    @Test
    fun nextHoursStartAtCurrentHour() {
        val f = OpenMeteo.parseForecast(sample, 0L)
        val next = f.nextHours(6)
        assertEquals(6, next.size)
        assertEquals(12, next.first().time.hour)
    }

    @Test
    fun summaryDescribesChange() {
        val f = OpenMeteo.parseForecast(sample, 0L)
        assertEquals("Ciel dégagé jusqu'à 14 h, nuages ensuite. Rafales jusqu'à 25 km/h.", Format.summary(f))
    }

    @Test
    fun parsesGeocoding() {
        val json = """{"results":[{"id":2996944,"name":"Lyon","latitude":45.75,"longitude":4.85,"country":"France","admin1":"Auvergne-Rhône-Alpes"},
            {"id":1,"name":"Lyons","latitude":43.0,"longitude":-77.0,"country":"États-Unis","admin1":null}]}"""
        val places = OpenMeteo.parseGeocoding(json)
        assertEquals(2, places.size)
        assertEquals("geo:2996944", places[0].id)
        assertEquals("Auvergne-Rhône-Alpes, France", places[0].detail)
        assertNull(places[1].region)
        assertTrue(OpenMeteo.parseGeocoding("{}").isEmpty())
    }

    @Test
    fun urlsAreLocaleIndependent() {
        val url = OpenMeteo.forecastUrl(48.8566, 2.3522)
        assertTrue(url.contains("latitude=48.8566&longitude=2.3522"))
        assertTrue(OpenMeteo.geocodingUrl("Saint-Étienne").contains("name=Saint-%C3%89tienne"))
    }

    @Test
    fun formatsValues() {
        assertEquals("−3°", Format.deg(-3.2, TemperatureUnit.Celsius))
        assertEquals("45°", Format.deg(7.2, TemperatureUnit.Fahrenheit))
        assertEquals("Nord-Est", Format.windDirection(45.0))
        assertEquals("Nord", Format.windDirection(350.0))
        assertEquals("Modéré", Format.uvLabel(4.0))
    }

    @Test
    fun detectsSevereWeather() {
        val stormy = sample.replace("\"weather_code\": [${codes.joinToString(",")}]", "\"weather_code\": [${(0 until 48).joinToString(",") { if (it == 15) "95" else "0" }}]")
        val place = Place(id = "geo:1", name = "Paris", latitude = 48.8, longitude = 2.3)
        val alerts = Alerts.detect(place, OpenMeteo.parseForecast(stormy, 0L))
        assertEquals(1, alerts.size)
        assertEquals("Orages à Paris", alerts[0].title)
        assertEquals("Orages prévus vers 15 h.", alerts[0].text)
        assertFalse(Alerts.detect(place, OpenMeteo.parseForecast(sample, 0L)).any())
    }

    @Test
    fun weatherCodesHaveFrenchLabels() {
        assertEquals("Nuit claire", WeatherCodes.label(0, isDay = false))
        assertEquals(Sky.Storm, WeatherCodes.sky(99, true))
        assertEquals(Sky.ClearNight, WeatherCodes.sky(1, false))
    }

    @Test
    fun parsesDetailsAndQuarters() {
        val f = OpenMeteo.parseForecast(sample, 0L)
        assertEquals(1024.6, f.current.pressure!!, 0.001)
        assertEquals(24140.0, f.current.visibility!!, 0.001)
        assertEquals(31.0, f.daily[0].windGustsMax!!, 0.001)
        assertEquals("8 h 17 min", Format.duration(f.daily[0].daylightSeconds!!))
        assertEquals(5, f.nextQuarters().size)
        assertEquals("Pluie prévue vers 13 h.", Format.nextRain(f.nextQuarters()))
        assertNull(f.airQuality)
    }

    @Test
    fun nextRainEndsAndAbsent() {
        val t = LocalDateTime.of(2026, 12, 10, 9, 0)
        val raining = listOf(1.0, 0.6, 0.0, 0.0).mapIndexed { i, p -> QuarterPoint(t.plusMinutes(15L * i), p) }
        assertEquals("Fin de la pluie vers 9 h 30.", Format.nextRain(raining))
        assertNull(Format.nextRain(raining.map { it.copy(precipitation = 0.0) }))
    }

    @Test
    fun parsesAirQuality() {
        val air = """{"current":{"time":"2026-12-10T12:00","european_aqi":34,"pm2_5":8.1,"pm10":12.6,"nitrogen_dioxide":null,"ozone":40.0}}"""
        val f = OpenMeteo.parseForecast(sample, 0L, air)
        assertEquals(34, f.airQuality?.europeanAqi)
        assertNull(f.airQuality?.no2)
        assertEquals("Correct", Format.aqiLabel(34))
        assertNull(OpenMeteo.parseForecast(sample, 0L, "{}").airQuality)
    }

    @Test
    fun moonPhases() {
        // Pleine lune du 4 décembre 2025, nouvelle lune du 20 décembre 2025 (UTC).
        assertEquals("Pleine lune", Moon.phaseName(LocalDateTime.of(2025, 12, 4, 23, 0)))
        assertTrue(Moon.illumination(LocalDateTime.of(2025, 12, 4, 23, 0)) > 0.97)
        assertEquals("Nouvelle lune", Moon.phaseName(LocalDateTime.of(2025, 12, 20, 1, 0)))
        assertTrue(Moon.illumination(LocalDateTime.of(2025, 12, 20, 1, 0)) < 0.03)
    }

    @Test
    fun formatsDetails() {
        assertEquals("24 km", Format.visibility(24140.0))
        assertEquals("2,5 km", Format.visibility(2500.0))
        assertEquals("800 m", Format.visibility(800.0))
        assertEquals("il y a 12 min", Format.updated(0L, 12 * 60_000L))
    }

    @Test
    fun placesRoundTrip() {
        val list = listOf(
            Place(id = "current", name = "Paris", latitude = 48.8, longitude = 2.3, isCurrentLocation = true),
            Place(id = "geo:2", name = "Lyon", region = "Rhône", country = "France", latitude = 45.7, longitude = 4.8),
        )
        assertEquals(list, WeatherStore.decode(WeatherStore.encode(list)))
        assertTrue(WeatherStore.decode("pas du json").isEmpty())
    }
}
