package fr.librexperia.weather.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.weatherDataStore: DataStore<Preferences> by preferencesDataStore(name = "weather")

/** Villes suivies et réglages propres à l'app Météo. */
class WeatherStore(private val context: Context) {
    private object Keys {
        val PLACES = stringPreferencesKey("places")
        val UNIT = stringPreferencesKey("unit")
        val ALERTS = booleanPreferencesKey("alerts")
        val USE_LOCATION = booleanPreferencesKey("use_location")
        val ALERTED = stringPreferencesKey("alerted")
    }

    val places: Flow<List<Place>> = context.weatherDataStore.data.map { decode(it[Keys.PLACES]) }
    val unit: Flow<TemperatureUnit> = context.weatherDataStore.data.map { prefs ->
        prefs[Keys.UNIT]?.let { runCatching { TemperatureUnit.valueOf(it) }.getOrNull() } ?: TemperatureUnit.Celsius
    }
    val alertsEnabled: Flow<Boolean> = context.weatherDataStore.data.map { it[Keys.ALERTS] ?: true }

    /** Vrai tant que l'utilisateur n'a pas retiré « Ma position » de la liste. */
    val useLocation: Flow<Boolean> = context.weatherDataStore.data.map { it[Keys.USE_LOCATION] ?: true }

    suspend fun currentPlaces(): List<Place> = places.first()

    suspend fun setPlaces(list: List<Place>) {
        context.weatherDataStore.edit { it[Keys.PLACES] = encode(list) }
    }

    suspend fun addPlace(place: Place) {
        context.weatherDataStore.edit { prefs ->
            val list = decode(prefs[Keys.PLACES])
            if (list.none { it.id == place.id }) prefs[Keys.PLACES] = encode(list + place)
        }
    }

    suspend fun removePlace(id: String) {
        context.weatherDataStore.edit { prefs ->
            prefs[Keys.PLACES] = encode(decode(prefs[Keys.PLACES]).filterNot { it.id == id })
            if (id == Place.CURRENT_ID) prefs[Keys.USE_LOCATION] = false
        }
    }

    /** Place (ou met à jour) la position actuelle en tête de liste. */
    suspend fun setCurrentLocation(place: Place) {
        context.weatherDataStore.edit { prefs ->
            val others = decode(prefs[Keys.PLACES]).filterNot { it.isCurrentLocation }
            prefs[Keys.PLACES] = encode(listOf(place.copy(id = Place.CURRENT_ID, isCurrentLocation = true)) + others)
            prefs[Keys.USE_LOCATION] = true
        }
    }

    suspend fun setUnit(unit: TemperatureUnit) {
        context.weatherDataStore.edit { it[Keys.UNIT] = unit.name }
    }

    suspend fun setAlerts(enabled: Boolean) {
        context.weatherDataStore.edit { it[Keys.ALERTS] = enabled }
    }

    /** Évite de notifier deux fois la même alerte (clé « lieu|jour|type »). */
    suspend fun markAlerted(key: String): Boolean {
        var isNew = false
        context.weatherDataStore.edit { prefs ->
            val set = prefs[Keys.ALERTED]?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
            if (key !in set) {
                isNew = true
                prefs[Keys.ALERTED] = (set.takeLast(40) + key).joinToString("\n")
            }
        }
        return isNew
    }

    companion object {
        fun encode(list: List<Place>): String = JSONArray().apply {
            list.forEach { p ->
                put(
                    JSONObject()
                        .put("id", p.id)
                        .put("name", p.name)
                        .put("region", p.region ?: "")
                        .put("country", p.country ?: "")
                        .put("lat", p.latitude)
                        .put("lon", p.longitude)
                        .put("current", p.isCurrentLocation),
                )
            }
        }.toString()

        fun decode(json: String?): List<Place> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    Place(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        region = o.optString("region").ifBlank { null },
                        country = o.optString("country").ifBlank { null },
                        latitude = o.getDouble("lat"),
                        longitude = o.getDouble("lon"),
                        isCurrentLocation = o.optBoolean("current", false),
                    )
                }
            }.getOrDefault(emptyList())
        }
    }
}
