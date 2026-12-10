package fr.librexperia.weather.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Prévisions Open-Meteo avec cache disque de 30 minutes par lieu
 * (cahier des charges). Le cache sert aussi aux widgets et hors connexion.
 */
class WeatherRepository(context: Context) {
    private val app = context.applicationContext
    val store = WeatherStore(app)
    private val cacheDir = File(app.filesDir, "forecasts").apply { mkdirs() }

    /** Prévisions en cache, même périmées (affichage immédiat, mode hors connexion). */
    suspend fun cached(place: Place): Forecast? = withContext(Dispatchers.IO) {
        val file = cacheFile(place)
        if (!file.exists()) return@withContext null
        runCatching {
            val o = JSONObject(file.readText())
            OpenMeteo.parseForecast(o.getString("data"), o.getLong("fetchedAt"), o.optString("air").ifBlank { null })
        }.getOrNull()
    }

    /**
     * Prévisions à jour : le cache s'il a moins de 30 minutes (sauf [force]),
     * sinon le réseau. En cas d'échec réseau, renvoie le cache s'il existe.
     */
    suspend fun forecast(place: Place, force: Boolean = false): Result<Forecast> = withContext(Dispatchers.IO) {
        val cached = cached(place)
        val now = System.currentTimeMillis()
        if (!force && cached != null && now - cached.fetchedAtMillis < CACHE_MILLIS) {
            return@withContext Result.success(cached)
        }
        try {
            val body = httpGet(OpenMeteo.forecastUrl(place.latitude, place.longitude))
            // Qualité de l'air : service séparé et facultatif (absent dans certaines régions).
            val air = runCatching { httpGet(OpenMeteo.airQualityUrl(place.latitude, place.longitude)) }.getOrNull()
            val forecast = OpenMeteo.parseForecast(body, now, air)
            cacheFile(place).writeText(
                JSONObject().put("fetchedAt", now).put("data", body).put("air", air ?: "").toString(),
            )
            Result.success(forecast)
        } catch (e: Exception) {
            if (cached != null) Result.success(cached) else Result.failure(e)
        }
    }

    suspend fun search(query: String): List<Place> = withContext(Dispatchers.IO) {
        if (query.trim().length < 2) return@withContext emptyList()
        OpenMeteo.parseGeocoding(httpGet(OpenMeteo.geocodingUrl(query)))
    }

    fun clearCache(place: Place) {
        cacheFile(place).delete()
    }

    private fun cacheFile(place: Place): File {
        // La position actuelle change : la clé suit les coordonnées arrondies.
        val key = if (place.isCurrentLocation) {
            "current_%.2f_%.2f".format(java.util.Locale.US, place.latitude, place.longitude)
        } else {
            place.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        }
        return File(cacheDir, "$key.json")
    }

    private fun httpGet(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "LibreXperia-Meteo/1.0 (Android)")
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val CACHE_MILLIS = 30 * 60 * 1000L

        @Volatile private var instance: WeatherRepository? = null
        fun get(context: Context): WeatherRepository =
            instance ?: synchronized(this) { instance ?: WeatherRepository(context).also { instance = it } }
    }
}
