package fr.librexperia.calculator

import android.content.Context
import fr.librexperia.calculator.engine.AngleMode
import fr.librexperia.calculator.engine.HistoryEntry
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal

/** Historique des calculs et préférences de la calculatrice, gardés sur l'appareil. */
class HistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("calculator", Context.MODE_PRIVATE)

    fun load(): List<HistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val o = array.getJSONObject(i)
                runCatching { HistoryEntry(o.getString("e"), o.getString("r"), BigDecimal(o.getString("v"))) }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    fun save(entries: List<HistoryEntry>) {
        val array = JSONArray()
        entries.take(MAX).forEach {
            array.put(JSONObject().put("e", it.expression).put("r", it.result).put("v", it.value.toPlainString()))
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

    fun last(): HistoryEntry? = load().firstOrNull()

    companion object {
        const val MAX = 100
        private const val KEY_HISTORY = "history"
        private const val KEY_ANGLE = "angle"
        private const val KEY_HINT = "rotation_hint_seen"
    }
}
