package fr.librexperia.clock.data

import android.icu.text.TimeZoneNames
import android.icu.util.ULocale
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/** Ville affichable pour un fuseau horaire. */
data class City(val zoneId: String, val name: String, val country: String) {
    val searchKey: String = normalize("$name $country $zoneId")
}

private fun normalize(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)

/** Noms des villes en français, fournis par les données ICU d'Android (aucune base à maintenir). */
object Cities {
    private val names: TimeZoneNames by lazy { TimeZoneNames.getInstance(ULocale.FRENCH) }

    fun name(zoneId: String): String =
        runCatching { names.getExemplarLocationName(zoneId) }.getOrNull()
            ?: zoneId.substringAfterLast('/').replace('_', ' ')

    private fun region(zoneId: String): String {
        val region = runCatching { android.icu.util.TimeZone.getRegion(zoneId) }.getOrNull()
        if (region.isNullOrBlank() || region == "001") return ""
        return Locale("", region).getDisplayCountry(Locale.FRENCH)
    }

    /** Toutes les villes, triées par nom (à appeler hors du fil principal). */
    fun all(): List<City> {
        val ids = ZoneId.getAvailableZoneIds().filter { id ->
            val area = id.substringBefore('/')
            '/' in id && area in AREAS && !id.startsWith("Etc/")
        }
        return ids.map { City(it, name(it), region(it)) }
            .distinctBy { it.name + it.country }
            .sortedWith(compareBy(java.text.Collator.getInstance(Locale.FRENCH)) { it.name })
    }

    fun filter(all: List<City>, query: String): List<City> {
        val q = normalize(query.trim())
        if (q.isEmpty()) return all
        return all.filter { q in it.searchKey }
    }

    /** Décalage en secondes du fuseau [zoneId] par rapport au fuseau local, à l'instant [now]. */
    fun offsetFromLocal(zoneId: String, now: Instant = Instant.now()): Int {
        val zone = runCatching { ZoneId.of(zoneId) }.getOrElse { ZoneId.systemDefault() }
        val local = ZoneId.systemDefault().rules.getOffset(now).totalSeconds
        return zone.rules.getOffset(now).totalSeconds - local
    }

    /** « Aujourd'hui, +0 h », « Demain, +8 h », « Hier, −6 h ». */
    fun relativeText(zoneId: String, now: Instant = Instant.now()): String {
        val zone = runCatching { ZoneId.of(zoneId) }.getOrElse { ZoneId.systemDefault() }
        val here = ZonedDateTime.ofInstant(now, ZoneId.systemDefault()).toLocalDate()
        val there = ZonedDateTime.ofInstant(now, zone).toLocalDate()
        val day = when {
            there.isAfter(here) -> "Demain"
            there.isBefore(here) -> "Hier"
            else -> "Aujourd'hui"
        }
        return "$day, ${TimeFormat.offset(offsetFromLocal(zoneId, now))}"
    }

    private val AREAS = setOf("Africa", "America", "Antarctica", "Asia", "Atlantic", "Australia", "Europe", "Indian", "Pacific")
}
