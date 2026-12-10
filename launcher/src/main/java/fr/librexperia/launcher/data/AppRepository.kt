package fr.librexperia.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale

/** Identifiant stable d'une activité lançable (paquet, classe, profil). */
data class AppKey(val packageName: String, val className: String, val userSerial: Long) {
    fun encode() = "$packageName/$className#$userSerial"

    companion object {
        fun decode(s: String): AppKey? {
            val slash = s.indexOf('/')
            val hash = s.lastIndexOf('#')
            if (slash <= 0 || hash <= slash) return null
            return AppKey(s.substring(0, slash), s.substring(slash + 1, hash), s.substring(hash + 1).toLongOrNull() ?: return null)
        }
    }
}

/** Catégorie utilisée par la Bibliothèque d'apps. */
enum class LibraryCategory(val title: String) {
    Social("Réseaux sociaux"),
    Utilities("Utilitaires"),
    Productivity("Productivité"),
    Creativity("Créativité"),
    Entertainment("Divertissement"),
    Games("Jeux"),
    Info("Infos et lecture"),
    Travel("Voyages"),
    Other("Autres"),
}

data class AppEntry(
    val key: AppKey,
    val label: String,
    val category: LibraryCategory,
    val firstInstallTime: Long,
    val isWorkProfile: Boolean,
    val user: UserHandle,
) {
    val component get() = ComponentName(key.packageName, key.className)
}

/**
 * Liste des apps lançables via LauncherApps (profil principal et profil travail),
 * tenue à jour en direct (installation, mise à jour, désinstallation).
 */
class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded

    /** Incrémenté à chaque changement de paquet : sert à invalider le cache d'icônes. */
    val packageEvents = MutableStateFlow(0)

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = changed(packageName)
        override fun onPackageAdded(packageName: String, user: UserHandle) = changed(packageName)
        override fun onPackageChanged(packageName: String, user: UserHandle) = changed(packageName)
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = changed(null)
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = changed(null)
    }

    private val changedListeners = mutableListOf<(String?) -> Unit>()

    fun addPackageListener(l: (String?) -> Unit) { changedListeners += l }

    private fun changed(pkg: String?) {
        changedListeners.forEach { it(pkg) }
        packageEvents.value++
        refresh()
    }

    init {
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        refresh()
    }

    fun refresh() {
        scope.launch {
            val collator = Collator.getInstance(Locale.FRENCH).apply { strength = Collator.PRIMARY }
            val me = Process.myUserHandle()
            val list = userManager.userProfiles.flatMap { user ->
                runCatching { launcherApps.getActivityList(null, user) }.getOrDefault(emptyList()).map { it.toEntry(user, user != me) }
            }.filter { it.key.packageName != context.packageName || it.key.className != MAIN_ACTIVITY }
                .sortedWith { a, b -> collator.compare(a.label, b.label) }
            _apps.value = list
            _loaded.value = true
        }
    }

    fun activityInfo(key: AppKey): LauncherActivityInfo? {
        val user = userForSerial(key.userSerial) ?: return null
        return runCatching {
            launcherApps.getActivityList(key.packageName, user).firstOrNull { it.componentName.className == key.className }
        }.getOrNull()
    }

    fun userForSerial(serial: Long): UserHandle? = userManager.getUserForSerialNumber(serial)

    private fun LauncherActivityInfo.toEntry(user: UserHandle, work: Boolean): AppEntry {
        val ai = applicationInfo
        return AppEntry(
            key = AppKey(componentName.packageName, componentName.className, userManager.getSerialNumberForUser(user)),
            label = label?.toString()?.trim().orEmpty().ifEmpty { componentName.packageName },
            category = categoryOf(ai),
            firstInstallTime = firstInstallTime,
            isWorkProfile = work,
            user = user,
        )
    }

    companion object {
        const val MAIN_ACTIVITY = "fr.librexperia.launcher.MainActivity"

        fun categoryOf(ai: ApplicationInfo): LibraryCategory = when (ai.category) {
            ApplicationInfo.CATEGORY_SOCIAL -> LibraryCategory.Social
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> LibraryCategory.Productivity
            ApplicationInfo.CATEGORY_IMAGE -> LibraryCategory.Creativity
            ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_AUDIO -> LibraryCategory.Entertainment
            ApplicationInfo.CATEGORY_GAME -> LibraryCategory.Games
            ApplicationInfo.CATEGORY_NEWS -> LibraryCategory.Info
            ApplicationInfo.CATEGORY_MAPS -> LibraryCategory.Travel
            ApplicationInfo.CATEGORY_ACCESSIBILITY -> LibraryCategory.Utilities
            else -> guessCategory(ai.packageName)
        }

        /** Repli quand l'app ne déclare pas de catégorie : quelques familles connues. */
        private fun guessCategory(pkg: String): LibraryCategory {
            val p = pkg.lowercase()
            return when {
                listOf("dialer", "contacts", "calculator", "clock", "deskclock", "files", "documentsui", "settings", "librexperia", "camera", "flashlight", "weather", "meteo").any { it in p } -> LibraryCategory.Utilities
                listOf("calendar", "agenda", "mail", "gmail", "docs", "office", "notes", "keep", "drive").any { it in p } -> LibraryCategory.Productivity
                listOf("photo", "gallery", "album", "lightroom", "snapseed").any { it in p } -> LibraryCategory.Creativity
                listOf("music", "spotify", "deezer", "netflix", "youtube", "video", "tv", "podcast").any { it in p } -> LibraryCategory.Entertainment
                listOf("whatsapp", "messenger", "facebook", "instagram", "twitter", "telegram", "signal", "snapchat", "tiktok", "discord", "messaging", "mms").any { it in p } -> LibraryCategory.Social
                listOf("maps", "uber", "sncf", "train", "booking", "airbnb").any { it in p } -> LibraryCategory.Travel
                else -> LibraryCategory.Other
            }
        }
    }
}
