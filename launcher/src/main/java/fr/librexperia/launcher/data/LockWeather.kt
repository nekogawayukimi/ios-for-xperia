package fr.librexperia.launcher.data

import android.content.Context
import android.net.Uri

/** Temps actuel fourni par l'app Météo (son cache), ou null si elle est absente ou vide. */
data class LockWeather(
    val place: String,
    val temperature: Int,
    val min: Int?,
    val max: Int?,
    val label: String,
    val fetchedAt: Long,
) {
    /** Position de la température actuelle entre la min et la max du jour, de 0 à 1. */
    val fraction: Float?
        get() {
            val lo = min ?: return null
            val hi = max ?: return null
            if (hi <= lo) return 0.5f
            return ((temperature - lo).toFloat() / (hi - lo)).coerceIn(0f, 1f)
        }

    companion object {
        private val URI: Uri = Uri.parse("content://fr.librexperia.weather.current/current")

        /** Au-delà de 6 h, la mesure est trop vieille pour être affichée. */
        const val MAX_AGE_MILLIS = 6 * 60 * 60 * 1000L

        fun load(context: Context, now: Long = System.currentTimeMillis()): LockWeather? = runCatching {
            context.contentResolver.query(URI, null, null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use null
                fun int(name: String): Int? = c.getColumnIndex(name).takeIf { it >= 0 && !c.isNull(it) }?.let(c::getInt)
                fun str(name: String): String = c.getColumnIndex(name).takeIf { it >= 0 }?.let(c::getString).orEmpty()
                val at = c.getColumnIndex("fetched_at").takeIf { it >= 0 }?.let(c::getLong) ?: 0L
                val t = int("temperature") ?: return@use null
                LockWeather(str("place"), t, int("min"), int("max"), str("label"), at)
                    .takeIf { now - it.fetchedAt in 0..MAX_AGE_MILLIS }
            }
        }.getOrNull() // App Météo absente ou permission non accordée.
    }
}
