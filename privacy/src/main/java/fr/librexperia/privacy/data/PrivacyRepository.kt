package fr.librexperia.privacy.data

import android.content.Context
import android.content.SharedPreferences
import fr.librexperia.privacy.filter.Decision
import fr.librexperia.privacy.filter.DomainFilter
import fr.librexperia.privacy.filter.TrackerCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Règles choisies par l'utilisateur. */
data class Rules(
    val enabled: Set<TrackerCategory>,
    val userAllow: Set<String>,
    val userBlock: Set<String>,
) {
    fun toFilter() = DomainFilter(enabled = enabled, userAllow = userAllow, userBlock = userBlock)
}

/** Ligne du journal des requêtes (gardé en mémoire seulement, jamais écrit sur disque). */
data class LogEntry(val time: Long, val domain: String, val type: Int, val decision: Decision)

data class Stats(
    val total: Long = 0,
    val blocked: Long = 0,
    val byCategory: Map<TrackerCategory, Long> = emptyMap(),
    val topBlocked: List<Pair<String, Long>> = emptyList(),
    val since: Long = System.currentTimeMillis(),
)

/** Serveur DNS auquel les requêtes autorisées sont transmises. */
enum class UpstreamDns(val label: String, val detail: String, val addresses: List<String>) {
    Network("DNS du réseau", "Celui de la box ou de l'opérateur (par défaut)", emptyList()),
    Quad9("Quad9", "Fondation suisse à but non lucratif, sans journal d'adresse IP", listOf("9.9.9.9", "149.112.112.112")),
    Cloudflare("Cloudflare", "1.1.1.1, journaux supprimés sous 25 h", listOf("1.1.1.1", "1.0.0.1")),
}

/** Réglages du tunnel : tout changement redémarre le VPN. */
data class TunnelSettings(val upstream: UpstreamDns, val excludedApps: Set<String>)

sealed interface ProtectionState {
    data object Off : ProtectionState
    data object Starting : ProtectionState
    data object On : ProtectionState
    data class Error(val message: String) : ProtectionState
}

/**
 * État partagé entre l'interface et le service VPN (même processus).
 * Règles et compteurs dans des SharedPreferences privées de l'app ; aucun envoi réseau.
 */
class PrivacyRepository(context: Context, scope: CoroutineScope) {
    private val rulesPrefs: SharedPreferences = context.getSharedPreferences("privacy_rules", Context.MODE_PRIVATE)
    private val statsPrefs: SharedPreferences = context.getSharedPreferences("privacy_stats", Context.MODE_PRIVATE)

    private val _rules = MutableStateFlow(loadRules())
    val rules: StateFlow<Rules> = _rules.asStateFlow()

    private val _state = MutableStateFlow<ProtectionState>(ProtectionState.Off)
    val state: StateFlow<ProtectionState> = _state.asStateFlow()

    private val _log = MutableStateFlow<List<LogEntry>>(emptyList())
    val log: StateFlow<List<LogEntry>> = _log.asStateFlow()

    private val _stats = MutableStateFlow(Stats())
    val stats: StateFlow<Stats> = _stats.asStateFlow()

    private val _tunnel = MutableStateFlow(loadTunnel())
    val tunnel: StateFlow<TunnelSettings> = _tunnel.asStateFlow()

    /** Pause temporaire du filtrage (horodatage de fin, 0 = pas de pause). */
    private val _pausedUntil = MutableStateFlow(0L)
    val pausedUntil: StateFlow<Long> = _pausedUntil.asStateFlow()

    /** « VPN permanent » et « Bloquer les connexions sans VPN » d'Android, lus par le service. */
    val alwaysOn = MutableStateFlow(false)
    val lockdown = MutableStateFlow(false)

    /** Nom du serveur DNS en amont utilisé (affiché dans l'app). */
    val upstreamLabel = MutableStateFlow<String?>(null)

    /** Serveur « DNS privé » (DoT) imposé dans Android : il contourne le filtrage. */
    val privateDnsHost = MutableStateFlow<String?>(null)

    // Données modifiées par le fil du VPN, publiées au plus une fois par seconde.
    private val lock = Any()
    private val ring = ArrayDeque<LogEntry>(LOG_SIZE)
    private var total = 0L
    private var blocked = 0L
    private val byCategory = HashMap<TrackerCategory, Long>()
    private val blockedDomains = HashMap<String, Long>()
    private var since = 0L
    private var dirty = false
    private var unsaved = false

    init {
        loadStats()
        publish()
        scope.launch {
            var ticks = 0
            while (true) {
                delay(1000)
                if (dirty) publish()
                if (++ticks % 30 == 0 && unsaved) saveStats()
            }
        }
    }

    var protectionWanted: Boolean
        get() = rulesPrefs.getBoolean(KEY_WANTED, false)
        set(v) = rulesPrefs.edit().putBoolean(KEY_WANTED, v).apply()

    fun setState(s: ProtectionState) {
        _state.value = s
        if (s != ProtectionState.On) _pausedUntil.value = 0L
    }

    fun pause(minutes: Int) {
        _pausedUntil.value = if (minutes <= 0) 0L else System.currentTimeMillis() + minutes * 60_000L
    }

    fun isPaused(now: Long = System.currentTimeMillis()) = _pausedUntil.value > now

    fun setUpstream(u: UpstreamDns) = updateTunnel { it.copy(upstream = u) }

    fun setAppExcluded(pkg: String, excluded: Boolean) = updateTunnel {
        it.copy(excludedApps = if (excluded) it.excludedApps + pkg else it.excludedApps - pkg)
    }

    private fun updateTunnel(f: (TunnelSettings) -> TunnelSettings) {
        val t = f(_tunnel.value)
        _tunnel.value = t
        rulesPrefs.edit()
            .putString(KEY_UPSTREAM, t.upstream.name)
            .putStringSet(KEY_EXCLUDED, HashSet(t.excludedApps))
            .apply()
    }

    private fun loadTunnel() = TunnelSettings(
        upstream = rulesPrefs.getString(KEY_UPSTREAM, null)
            ?.let { n -> UpstreamDns.entries.firstOrNull { it.name == n } } ?: UpstreamDns.Network,
        excludedApps = rulesPrefs.getStringSet(KEY_EXCLUDED, emptySet()).orEmpty().toSet(),
    )

    /** Exporte règles et réglages en JSON (sauvegarde manuelle, partagée par l'utilisateur). */
    fun exportJson(): String {
        val r = _rules.value
        val t = _tunnel.value
        return JSONObject()
            .put("format", "libre-xperia-privacy/1")
            .put("categories", org.json.JSONArray(r.enabled.map { it.name }))
            .put("allow", org.json.JSONArray(r.userAllow.sorted()))
            .put("block", org.json.JSONArray(r.userBlock.sorted()))
            .put("upstream", t.upstream.name)
            .put("excludedApps", org.json.JSONArray(t.excludedApps.sorted()))
            .toString(2)
    }

    /** Importe une sauvegarde ; renvoie le nombre de règles lues, ou null si le fichier est invalide. */
    fun importJson(text: String): Int? {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return null
        if (o.optString("format") != "libre-xperia-privacy/1") return null
        fun strings(key: String): Set<String> {
            val a = o.optJSONArray(key) ?: return emptySet()
            return (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() }.toSet()
        }
        val allow = strings("allow").filter { DomainFilter.isValidDomain(it) }.map { DomainFilter.normalize(it) }.toSet()
        val block = strings("block").filter { DomainFilter.isValidDomain(it) }.map { DomainFilter.normalize(it) }.toSet() - allow
        val cats = if (o.has("categories")) {
            strings("categories").mapNotNull { n -> TrackerCategory.entries.firstOrNull { it.name == n } }.toSet()
        } else {
            TrackerCategory.entries.filter { it.defaultOn }.toSet()
        }
        updateRules { Rules(enabled = cats, userAllow = allow, userBlock = block) }
        val up = UpstreamDns.entries.firstOrNull { it.name == o.optString("upstream") } ?: UpstreamDns.Network
        updateTunnel { TunnelSettings(up, strings("excludedApps").filter { it.matches(Regex("[A-Za-z0-9_.]{1,255}")) }.toSet()) }
        return allow.size + block.size
    }

    fun setCategory(c: TrackerCategory, on: Boolean) = updateRules {
        it.copy(enabled = if (on) it.enabled + c else it.enabled - c)
    }

    /** null : retour à la règle par défaut pour ce domaine. */
    fun setUserRule(domain: String, allow: Boolean?) = updateRules {
        val d = DomainFilter.normalize(domain)
        when (allow) {
            true -> it.copy(userAllow = it.userAllow + d, userBlock = it.userBlock - d)
            false -> it.copy(userAllow = it.userAllow - d, userBlock = it.userBlock + d)
            null -> it.copy(userAllow = it.userAllow - d, userBlock = it.userBlock - d)
        }
    }

    fun record(entry: LogEntry) = synchronized(lock) {
        if (ring.size >= LOG_SIZE) ring.removeFirst()
        ring.addLast(entry)
        total++
        if (entry.decision.blocked) {
            blocked++
            entry.decision.category?.let { byCategory[it] = (byCategory[it] ?: 0) + 1 }
            if (blockedDomains.size < MAX_DOMAINS || entry.domain in blockedDomains) {
                blockedDomains[entry.domain] = (blockedDomains[entry.domain] ?: 0) + 1
            }
        }
        dirty = true
        unsaved = true
    }

    fun clearLog() = synchronized(lock) {
        ring.clear()
        dirty = true
    }

    fun resetStats() {
        synchronized(lock) {
            total = 0; blocked = 0; byCategory.clear(); blockedDomains.clear()
            since = System.currentTimeMillis()
            dirty = true; unsaved = true
        }
        saveStats()
        publish()
    }

    fun flush() {
        if (unsaved) saveStats()
        publish()
    }

    private fun publish() {
        val (entries, stats) = synchronized(lock) {
            dirty = false
            ring.toList().asReversed() to Stats(
                total = total,
                blocked = blocked,
                byCategory = HashMap(byCategory),
                topBlocked = blockedDomains.entries.sortedByDescending { it.value }.take(10).map { it.key to it.value },
                since = since,
            )
        }
        _log.value = entries
        _stats.value = stats
    }

    private fun updateRules(f: (Rules) -> Rules) {
        val r = f(_rules.value)
        _rules.value = r
        rulesPrefs.edit()
            .putStringSet(KEY_ENABLED, r.enabled.mapTo(HashSet()) { it.name })
            .putStringSet(KEY_ALLOW, HashSet(r.userAllow))
            .putStringSet(KEY_BLOCK, HashSet(r.userBlock))
            .apply()
    }

    private fun loadRules(): Rules {
        val enabled = rulesPrefs.getStringSet(KEY_ENABLED, null)
            ?.mapNotNullTo(HashSet()) { n -> TrackerCategory.entries.firstOrNull { it.name == n } }
            ?: TrackerCategory.entries.filter { it.defaultOn }.toSet()
        return Rules(
            enabled = enabled,
            userAllow = rulesPrefs.getStringSet(KEY_ALLOW, emptySet()).orEmpty().toSet(),
            userBlock = rulesPrefs.getStringSet(KEY_BLOCK, emptySet()).orEmpty().toSet(),
        )
    }

    private fun loadStats() = synchronized(lock) {
        total = statsPrefs.getLong("total", 0)
        blocked = statsPrefs.getLong("blocked", 0)
        since = statsPrefs.getLong("since", System.currentTimeMillis())
        runCatching {
            val cats = JSONObject(statsPrefs.getString("categories", "{}") ?: "{}")
            TrackerCategory.entries.forEach { c -> if (cats.has(c.name)) byCategory[c] = cats.getLong(c.name) }
            val doms = JSONObject(statsPrefs.getString("domains", "{}") ?: "{}")
            doms.keys().forEach { k -> blockedDomains[k] = doms.getLong(k) }
        }
    }

    private fun saveStats() {
        val editor = synchronized(lock) {
            unsaved = false
            val cats = JSONObject().apply { byCategory.forEach { (c, n) -> put(c.name, n) } }
            val doms = JSONObject().apply { blockedDomains.forEach { (d, n) -> put(d, n) } }
            statsPrefs.edit()
                .putLong("total", total)
                .putLong("blocked", blocked)
                .putLong("since", since)
                .putString("categories", cats.toString())
                .putString("domains", doms.toString())
        }
        editor.apply()
    }

    private companion object {
        const val LOG_SIZE = 500
        const val MAX_DOMAINS = 2000
        const val KEY_WANTED = "protection_wanted"
        const val KEY_ENABLED = "enabled_categories"
        const val KEY_ALLOW = "user_allow"
        const val KEY_BLOCK = "user_block"
        const val KEY_UPSTREAM = "upstream"
        const val KEY_EXCLUDED = "excluded_apps"
    }
}
