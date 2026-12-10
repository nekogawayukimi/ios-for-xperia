package fr.librexperia.calculator

import android.content.Context
import fr.librexperia.calculator.engine.AngleMode
import fr.librexperia.calculator.engine.HistoryEntry
import fr.librexperia.calculator.engine.UnitCategory
import fr.librexperia.calculator.engine.Units
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal

/** Historique des calculs et préférences de la calculatrice, gardés sur l'appareil uniquement. */
class HistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("calculator", Context.MODE_PRIVATE)

    fun load(): List<HistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val o = array.getJSONObject(i)
                runCatching {
                    HistoryEntry(o.getString("e"), o.getString("r"), BigDecimal(o.getString("v")), o.optLong("t", 0L))
                }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    fun save(entries: List<HistoryEntry>) {
        val array = JSONArray()
        entries.take(MAX).forEach {
            array.put(
                JSONObject().put("e", it.expression).put("r", it.result).put("v", it.value.toPlainString()).put("t", it.time),
            )
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    var angle: AngleMode
        get() = if (prefs.getString(KEY_ANGLE, null) == AngleMode.Radians.name) AngleMode.Radians else AngleMode.Degrees
        set(value) { prefs.edit().putString(KEY_ANGLE, value.name).apply() }

    /** L'astuce « Tourner le téléphone » disparaît après le premier passage en paysage. */
    var rotationHintSeen: Boolean
        get() = prefs.getBoolean(KEY_HINT, false)
        set(value) { prefs.edit().putBoolean(KEY_HINT, value).apply() }

    var haptics: Boolean
        get() = prefs.getBoolean(KEY_HAPTICS, true)
        set(value) { prefs.edit().putBoolean(KEY_HAPTICS, value).apply() }

    /** Désactivé : les calculs ne sont plus enregistrés (l'historique existant est effacé). */
    var keepHistory: Boolean
        get() = prefs.getBoolean(KEY_KEEP, true)
        set(value) { prefs.edit().putBoolean(KEY_KEEP, value).apply() }

    var converterOn: Boolean
        get() = prefs.getBoolean(KEY_CONVERTER, false)
        set(value) { prefs.edit().putBoolean(KEY_CONVERTER, value).apply() }

    var category: UnitCategory
        get() = prefs.getString(KEY_CATEGORY, null)?.let { runCatching { UnitCategory.valueOf(it) }.getOrNull() } ?: UnitCategory.Length
        set(value) { prefs.edit().putString(KEY_CATEGORY, value.name).apply() }

    /** Unités choisies pour une catégorie (de, vers). */
    fun units(category: UnitCategory): Pair<String, String> {
        val d = Units.defaults(category)
        return (prefs.getString("from_${category.name}", null) ?: d.first) to (prefs.getString("to_${category.name}", null) ?: d.second)
    }

    fun setUnits(category: UnitCategory, from: String, to: String) {
        prefs.edit().putString("from_${category.name}", from).putString("to_${category.name}", to).apply()
    }

    /** Derniers taux de change reçus (JSON brut) et heure de réception. */
    var ratesJson: String?
        get() = prefs.getString(KEY_RATES, null)
        set(value) { prefs.edit().putString(KEY_RATES, value).putLong(KEY_RATES_AT, System.currentTimeMillis()).apply() }

    val ratesFetchedAt: Long get() = prefs.getLong(KEY_RATES_AT, 0L)

    fun last(): HistoryEntry? = load().firstOrNull()

    companion object {
        const val MAX = 100
        private const val KEY_HISTORY = "history"
        private const val KEY_ANGLE = "angle"
        private const val KEY_HINT = "rotation_hint_seen"
        private const val KEY_HAPTICS = "haptics"
        private const val KEY_KEEP = "keep_history"
        private const val KEY_CONVERTER = "converter_on"
        private const val KEY_CATEGORY = "converter_category"
        private const val KEY_RATES = "rates_json"
        private const val KEY_RATES_AT = "rates_at"
    }
}
