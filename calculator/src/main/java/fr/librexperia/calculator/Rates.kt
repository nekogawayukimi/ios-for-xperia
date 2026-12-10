package fr.librexperia.calculator

import fr.librexperia.calculator.engine.Units
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL

/** Taux de change du jour (taux de référence de la BCE). */
data class Rates(val date: String, val values: Map<String, BigDecimal>)

/**
 * Taux de change publiés par la BCE, via le service libre Frankfurter (sans compte ni clé).
 * Seule la catégorie « Devises » déclenche une requête ; aucune donnée personnelle n'est envoyée.
 */
object RatesClient {
    private const val URL_LATEST = "https://api.frankfurter.dev/v1/latest?base=EUR"
    private const val MAX_BYTES = 64 * 1024

    /** Taux à jour si les derniers ont plus de 6 h, sinon ceux du cache. Null si rien n'est disponible. */
    suspend fun get(store: HistoryStore, force: Boolean = false): Rates? {
        val cached = store.ratesJson?.let(::parse)
        val fresh = System.currentTimeMillis() - store.ratesFetchedAt < 6 * 3600_000L
        if (cached != null && fresh && !force) return cached
        val downloaded = withContext(Dispatchers.IO) { runCatching { download() }.getOrNull() }
        val parsed = downloaded?.let(::parse)
        if (parsed != null) {
            store.ratesJson = downloaded
            return parsed
        }
        return cached
    }

    private fun download(): String {
        val conn = URL(URL_LATEST).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val bytes = conn.inputStream.use { input ->
                val buf = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                while (true) {
                    val n = input.read(chunk)
                    if (n < 0) break
                    buf.write(chunk, 0, n)
                    if (buf.size() > MAX_BYTES) error("réponse trop longue")
                }
                buf.toByteArray()
            }
            return String(bytes, Charsets.UTF_8)
        } finally {
            conn.disconnect()
        }
    }

    fun parse(json: String): Rates? = runCatching {
        val o = JSONObject(json)
        val ratesObj = o.getJSONObject("rates")
        val map = mutableMapOf<String, BigDecimal>()
        for (code in Units.currencyNames.keys) {
            if (ratesObj.has(code)) {
                val v = BigDecimal(ratesObj.get(code).toString())
                if (v.signum() > 0) map[code] = v
            }
        }
        if (map.isEmpty()) null else Rates(o.optString("date", ""), map)
    }.getOrNull()
}
