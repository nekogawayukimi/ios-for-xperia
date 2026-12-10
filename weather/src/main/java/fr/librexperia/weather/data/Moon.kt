package fr.librexperia.weather.data

import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

/** Phase de la lune calculée localement (mois synodique moyen). */
object Moon {
    private const val SYNODIC_DAYS = 29.530588853
    /** Nouvelle lune de référence : 6 janvier 2000 à 18 h 14 UTC. */
    private val REFERENCE = LocalDateTime.of(2000, 1, 6, 18, 14)

    /** Âge de la lune en jours (0 = nouvelle lune). */
    fun age(at: LocalDateTime): Double {
        val minutes = ChronoUnit.MINUTES.between(REFERENCE.toInstant(ZoneOffset.UTC), at.toInstant(ZoneOffset.UTC)).toDouble()
        val days = minutes / 1440.0
        return ((days % SYNODIC_DAYS) + SYNODIC_DAYS) % SYNODIC_DAYS
    }

    /** Part éclairée du disque, de 0 à 1. */
    fun illumination(at: LocalDateTime): Double = (1 - cos(2 * PI * age(at) / SYNODIC_DAYS)) / 2

    fun phaseName(at: LocalDateTime): String {
        val a = age(at)
        return when {
            a < 1.0 || a >= SYNODIC_DAYS - 1.0 -> "Nouvelle lune"
            a < 6.4 -> "Premier croissant"
            a < 8.4 -> "Premier quartier"
            a < 13.8 -> "Gibbeuse croissante"
            a < 15.8 -> "Pleine lune"
            a < 21.1 -> "Gibbeuse décroissante"
            a < 23.1 -> "Dernier quartier"
            else -> "Dernier croissant"
        }
    }

    /** Nombre de jours avant la prochaine pleine lune (arrondi). */
    fun daysToFullMoon(at: LocalDateTime): Int {
        val a = age(at)
        val full = SYNODIC_DAYS / 2
        val d = if (a <= full) full - a else SYNODIC_DAYS - a + full
        return d.roundToInt()
    }

    fun isWaxing(at: LocalDateTime): Boolean = age(at) < SYNODIC_DAYS / 2
}
