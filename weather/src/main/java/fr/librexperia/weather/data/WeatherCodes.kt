package fr.librexperia.weather.data

import fr.librexperia.weather.R

/** Grandes familles de temps, utilisées pour les fonds animés et les widgets. */
enum class Sky { ClearDay, ClearNight, CloudyDay, CloudyNight, Rain, Snow, Storm, Fog }

/** Interprétation des codes météo WMO renvoyés par Open-Meteo. */
object WeatherCodes {
    fun label(code: Int, isDay: Boolean = true): String = when (code) {
        0 -> if (isDay) "Ensoleillé" else "Nuit claire"
        1 -> if (isDay) "Plutôt ensoleillé" else "Plutôt dégagé"
        2 -> "Partiellement nuageux"
        3 -> "Couvert"
        45 -> "Brouillard"
        48 -> "Brouillard givrant"
        51 -> "Bruine légère"
        53 -> "Bruine"
        55 -> "Bruine dense"
        56, 57 -> "Bruine verglaçante"
        61 -> "Pluie faible"
        63 -> "Pluie"
        65 -> "Forte pluie"
        66, 67 -> "Pluie verglaçante"
        71 -> "Faibles chutes de neige"
        73 -> "Neige"
        75 -> "Fortes chutes de neige"
        77 -> "Grains de neige"
        80, 81 -> "Averses"
        82 -> "Violentes averses"
        85, 86 -> "Averses de neige"
        95 -> "Orages"
        96, 99 -> "Orages de grêle"
        else -> "Conditions inconnues"
    }

    /** Pictogramme (vecteur du module, partagé par l'app et les widgets). */
    fun icon(code: Int, isDay: Boolean = true): Int = when (code) {
        0 -> if (isDay) R.drawable.wx_sun else R.drawable.wx_moon
        1, 2 -> if (isDay) R.drawable.wx_sun_cloud else R.drawable.wx_moon_cloud
        3 -> R.drawable.wx_cloud
        45, 48 -> R.drawable.wx_fog
        51, 53, 55 -> R.drawable.wx_drizzle
        56, 57, 66, 67 -> R.drawable.wx_sleet
        61, 63, 80, 81 -> R.drawable.wx_rain
        65, 82 -> R.drawable.wx_heavy_rain
        71, 73, 75, 77, 85, 86 -> R.drawable.wx_snow
        95, 96, 99 -> R.drawable.wx_thunder
        else -> R.drawable.wx_cloud
    }

    fun sky(code: Int, isDay: Boolean): Sky = when (code) {
        0, 1 -> if (isDay) Sky.ClearDay else Sky.ClearNight
        2, 3 -> if (isDay) Sky.CloudyDay else Sky.CloudyNight
        45, 48 -> Sky.Fog
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> Sky.Rain
        71, 73, 75, 77, 85, 86 -> Sky.Snow
        95, 96, 99 -> Sky.Storm
        else -> if (isDay) Sky.CloudyDay else Sky.CloudyNight
    }

    /** Famille grossière pour le résumé texte (« dégagé jusqu'à 14 h, nuageux ensuite »). */
    fun group(code: Int): Int = when (code) {
        0, 1 -> 0
        2, 3 -> 1
        45, 48 -> 2
        in 51..67, in 80..82 -> 3
        in 71..77, 85, 86 -> 4
        in 95..99 -> 5
        else -> 1
    }

    fun groupLabel(group: Int): String = when (group) {
        0 -> "Ciel dégagé"
        1 -> "Temps nuageux"
        2 -> "Brouillard"
        3 -> "Pluie"
        4 -> "Neige"
        5 -> "Orages"
        else -> "Temps variable"
    }

    fun groupLater(group: Int): String = when (group) {
        0 -> "éclaircies ensuite"
        1 -> "nuages ensuite"
        2 -> "brouillard ensuite"
        3 -> "pluie ensuite"
        4 -> "neige ensuite"
        5 -> "orages ensuite"
        else -> "temps variable ensuite"
    }

    fun isSevere(code: Int): Boolean = code in setOf(65, 66, 67, 75, 82, 86, 95, 96, 99)
}
