package fr.librexperia.launcher.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File

/**
 * Enregistre la disposition à chaque modification (fichier JSON interne, écriture
 * atomique) et la réconcilie avec les apps installées.
 */
class LayoutStore(
    private val context: Context,
    private val apps: AppRepository,
    private val settings: LauncherSettings,
) {
    private val file = File(context.filesDir, "home_layout.json")
    private val knownFile = File(context.filesDir, "known_apps.txt")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val _layout = MutableStateFlow(HomeLayout())
    val layout: StateFlow<HomeLayout> = _layout
    @Volatile private var loaded = false

    /** Vrai quand la disposition enregistrée a été relue sans erreur (ou n'existait pas). */
    @Volatile var readCleanly = false
        private set
    private val lock = Any()

    init {
        scope.launch {
            mutex.withLock {
                val read = readFile()
                _layout.value = read ?: HomeLayout()
                readCleanly = read != null || !file.exists()
                loaded = true
            }
            combine(apps.apps, apps.loaded) { list, ok -> list to ok }.collect { (list, ok) ->
                if (ok) reconcile(list)
            }
        }
    }

    private fun readFile(): HomeLayout? = runCatching {
        if (file.exists()) HomeLayout.fromJson(JSONObject(file.readText())) else null
    }.getOrNull()

    private fun writeFile(layout: HomeLayout) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(layout.toJson().toString())
        tmp.renameTo(file)
    }

    /** Applique la modification tout de suite à l'écran, puis l'enregistre en arrière-plan. */
    fun update(transform: (HomeLayout) -> HomeLayout) {
        val next: HomeLayout
        synchronized(lock) {
            val current = _layout.value
            next = transform(current)
            if (next == current) return
            _layout.value = next
        }
        scope.launch { mutex.withLock { writeFile(next) } }
    }

    fun replace(layout: HomeLayout) = update { layout }

    /** Première ouverture : dock (Téléphone, Navigateur, Messages, Musique) puis apps par ordre alphabétique. */
    private fun firstLayout(list: List<AppEntry>, capacity: Int): HomeLayout {
        val dockWanted = listOf(
            listOf("fr.librexperia.phone", "dialer", "phone"),
            listOf("chrome", "browser", "firefox"),
            listOf("fr.librexperia.messages", "messaging", "mms", "messages"),
            listOf("music", "spotify", "deezer", "camera"),
        )
        val dock = mutableListOf<AppKey>()
        for (wanted in dockWanted) {
            val match = list.firstOrNull { e -> e.key !in dock && !e.isWorkProfile && wanted.any { w -> w in e.key.packageName.lowercase() } }
            if (match != null) dock += match.key
        }
        val rest = list.filter { it.key !in dock }.map { HomeItem.App(it.key) }
        val pages = rest.chunked(capacity).ifEmpty { listOf(emptyList()) }
        return HomeLayout(pages, dock)
    }

    private suspend fun reconcile(list: List<AppEntry>) {
        if (!loaded) return
        val s = settings.snapshot.first()
        val capacity = s.columns * s.rows
        val installed = list.map { it.key }.toSet()
        val known = readKnown()
        val firstRun = !file.exists()
        val layout: HomeLayout
        synchronized(lock) {
            var l = _layout.value
            if (firstRun) {
                l = firstLayout(list, capacity)
            } else {
                val placed = l.allKeys()
                l = l.without(placed - installed)
                val fresh = installed - placed - known
                // L'icône « Réglages Libre Xperia » est toujours ajoutée à l'accueil à sa première apparition.
                val toAdd = if (s.newAppsOnHome) fresh else fresh.filter { it.className.endsWith(".SettingsLauncher") }.toSet()
                for (k in list.filter { it.key in toAdd }.map { it.key }) l = l.withAppAppended(k, s.columns, s.rows)
            }
            _layout.value = l
            layout = l
        }
        writeKnown(installed)
        mutex.withLock { writeFile(layout) }
    }

    private fun readKnown(): Set<AppKey> = runCatching {
        if (knownFile.exists()) knownFile.readLines().mapNotNull { AppKey.decode(it) }.toSet() else emptySet()
    }.getOrDefault(emptySet())

    private fun writeKnown(keys: Set<AppKey>) {
        runCatching { knownFile.writeText(keys.joinToString("\n") { it.encode() }) }
    }

    /** Export JSON complet (disposition) pour la sauvegarde. */
    fun exportJson(): JSONObject = _layout.value.toJson()

    fun importJson(o: JSONObject) {
        val l = HomeLayout.fromJson(o)
        val installed = apps.apps.value.map { it.key }.toSet()
        // Un widget ne se restaure pas depuis un fichier : seuls ceux encore actifs sur ce téléphone sont gardés.
        val alive = runCatching { fr.librexperia.launcher.LibreLauncherApp.instance.widgets.host.appWidgetIds.toSet() }.getOrDefault(emptySet())
        val cleaned = l.copy(
            pages = l.pages.map { p -> p.filter { it !is HomeItem.Widget || it.appWidgetId in alive } }.compactPages(),
            today = l.today.filter { it.appWidgetId in alive },
        )
        replace(cleaned.without(cleaned.allKeys() - installed))
    }
}
