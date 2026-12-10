package fr.librexperia.weather.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Temps actuel du premier lieu suivi, lu dans le cache (jamais de requête réseau),
 * pour le widget rond de l'écran de verrouillage du launcher.
 * content://fr.librexperia.weather.current/current, réservé aux apps signées
 * avec la même clé (permission fr.librexperia.permission.READ_WEATHER).
 */
class CurrentWeatherProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val cursor = MatrixCursor(COLUMNS)
        if (uri.pathSegments.singleOrNull() != "current") return cursor
        val context = context ?: return cursor
        val repo = WeatherRepository.get(context)
        runBlocking {
            val place = repo.store.currentPlaces().firstOrNull() ?: return@runBlocking
            val unit = repo.store.unit.first()
            val f = repo.cached(place) ?: return@runBlocking
            val today = f.today
            cursor.addRow(
                arrayOf<Any?>(
                    place.name,
                    Format.temp(f.current.temperature, unit),
                    today?.let { Format.temp(it.min, unit) },
                    today?.let { Format.temp(it.max, unit) },
                    f.current.code,
                    if (f.current.isDay) 1 else 0,
                    WeatherCodes.label(f.current.code, f.current.isDay),
                    f.fetchedAtMillis,
                ),
            )
        }
        return cursor
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.item/vnd.fr.librexperia.weather.current"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        val COLUMNS = arrayOf("place", "temperature", "min", "max", "code", "is_day", "label", "fetched_at")
    }
}
