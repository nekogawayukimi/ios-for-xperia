package fr.librexperia.launcher.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import fr.librexperia.data.CommonKeys
import fr.librexperia.data.libreDataStore
import fr.librexperia.design.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

/** Action associée à un geste sur l'accueil. */
enum class SwipeAction(val label: String) {
    Search("Recherche"), ControlCenter("Contrôle"), Notifications("Notifications"), SystemShade("Volet Android"), None("Aucune")
}

data class LauncherPrefs(
    val columns: Int = 4,
    val rows: Int = 6,
    val iconStyle: IconStyle = IconStyle.Default,
    val largeIcons: Boolean = false,
    val glassAlpha: Float = 0.16f,
    val tintColor: Int = 0xFF2F7BF6.toInt(),
    val themeMode: ThemeMode = ThemeMode.Dark,
    val newAppsOnHome: Boolean = true,
    val badges: Boolean = true,
    val showSearchButton: Boolean = true,
    val wallpaper: String = "aurore",
    val lockScreen: Boolean = false,
    val onboardingDone: Boolean = false,
    val swipeCenter: SwipeAction = SwipeAction.Search,
    val swipeRight: SwipeAction = SwipeAction.ControlCenter,
    val swipeLeft: SwipeAction = SwipeAction.Notifications,
    val searchEngine: String = "google",
    val launchCounts: Map<String, Int> = emptyMap(),
    val controlCenter: List<CcModule> = ControlCenterLayout.DEFAULT,
) {
    val capacity get() = columns * rows
}

class LauncherSettings(private val context: Context) {
    private object K {
        val COLUMNS = intPreferencesKey("columns")
        val ICON_STYLE = stringPreferencesKey("icon_style")
        val LARGE_ICONS = booleanPreferencesKey("large_icons")
        val GLASS = floatPreferencesKey("glass_alpha")
        val TINT = intPreferencesKey("tint_color")
        val NEW_APPS = booleanPreferencesKey("new_apps_on_home")
        val BADGES = booleanPreferencesKey("badges")
        val SEARCH_BUTTON = booleanPreferencesKey("search_button")
        val WALLPAPER = stringPreferencesKey("wallpaper")
        val LOCK = booleanPreferencesKey("lock_screen")
        val ONBOARDING = booleanPreferencesKey("onboarding_done")
        val SWIPE_CENTER = stringPreferencesKey("swipe_center")
        val SWIPE_RIGHT = stringPreferencesKey("swipe_right")
        val SWIPE_LEFT = stringPreferencesKey("swipe_left")
        val ENGINE = stringPreferencesKey("search_engine")
        val LAUNCHES = stringPreferencesKey("launch_counts")
        val CONTROL_CENTER = stringPreferencesKey("control_center")
    }

    private val store = context.libreDataStore

    val snapshot: Flow<LauncherPrefs> = store.data.map { p -> p.toPrefs() }

    private fun Preferences.toPrefs(): LauncherPrefs {
        val d = LauncherPrefs()
        return LauncherPrefs(
            columns = (this[K.COLUMNS] ?: d.columns).coerceIn(3, 6),
            iconStyle = this[K.ICON_STYLE]?.let { enumOr(it, d.iconStyle) } ?: d.iconStyle,
            largeIcons = this[K.LARGE_ICONS] ?: d.largeIcons,
            glassAlpha = (this[K.GLASS] ?: d.glassAlpha).coerceIn(0.08f, 0.70f),
            tintColor = this[K.TINT] ?: d.tintColor,
            themeMode = this[CommonKeys.THEME_MODE]?.let { enumOr(it, d.themeMode) } ?: d.themeMode,
            newAppsOnHome = this[K.NEW_APPS] ?: d.newAppsOnHome,
            badges = this[K.BADGES] ?: d.badges,
            showSearchButton = this[K.SEARCH_BUTTON] ?: d.showSearchButton,
            wallpaper = this[K.WALLPAPER] ?: d.wallpaper,
            lockScreen = this[K.LOCK] ?: d.lockScreen,
            onboardingDone = this[K.ONBOARDING] ?: d.onboardingDone,
            swipeCenter = this[K.SWIPE_CENTER]?.let { enumOr(it, d.swipeCenter) } ?: d.swipeCenter,
            swipeRight = this[K.SWIPE_RIGHT]?.let { enumOr(it, d.swipeRight) } ?: d.swipeRight,
            swipeLeft = this[K.SWIPE_LEFT]?.let { enumOr(it, d.swipeLeft) } ?: d.swipeLeft,
            searchEngine = this[K.ENGINE] ?: d.searchEngine,
            launchCounts = this[K.LAUNCHES]?.let { decodeCounts(it) } ?: emptyMap(),
            controlCenter = ControlCenterLayout.decode(this[K.CONTROL_CENTER]),
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String, default: E): E =
        runCatching { enumValueOf<E>(name) }.getOrDefault(default)

    suspend fun setColumns(v: Int) = store.edit { it[K.COLUMNS] = v }
    suspend fun setIconStyle(v: IconStyle) = store.edit { it[K.ICON_STYLE] = v.name }
    suspend fun setLargeIcons(v: Boolean) = store.edit { it[K.LARGE_ICONS] = v }
    suspend fun setGlassAlpha(v: Float) = store.edit { it[K.GLASS] = v.coerceIn(0.08f, 0.70f) }
    suspend fun setTint(v: Int) = store.edit { it[K.TINT] = v }
    suspend fun setThemeMode(v: ThemeMode) = store.edit { it[CommonKeys.THEME_MODE] = v.name }
    suspend fun setNewAppsOnHome(v: Boolean) = store.edit { it[K.NEW_APPS] = v }
    suspend fun setBadges(v: Boolean) = store.edit { it[K.BADGES] = v }
    suspend fun setShowSearchButton(v: Boolean) = store.edit { it[K.SEARCH_BUTTON] = v }
    suspend fun setWallpaper(v: String) = store.edit { it[K.WALLPAPER] = v }
    suspend fun setLockScreen(v: Boolean) = store.edit { it[K.LOCK] = v }
    suspend fun setOnboardingDone(v: Boolean) = store.edit { it[K.ONBOARDING] = v }
    suspend fun setSwipe(zone: String, v: SwipeAction) {
        val key = when (zone) {
            "center" -> K.SWIPE_CENTER
            "right" -> K.SWIPE_RIGHT
            else -> K.SWIPE_LEFT
        }
        store.edit { it[key] = v.name }
    }
    suspend fun setSearchEngine(v: String) = store.edit { it[K.ENGINE] = v }
    suspend fun setControlCenter(v: List<CcModule>) = store.edit { it[K.CONTROL_CENTER] = ControlCenterLayout.encode(v.distinct()) }

    /** Compte les lancements pour les « Suggestions » (sans accès aux données d'utilisation). */
    suspend fun recordLaunch(key: AppKey) = store.edit {
        val counts = it[K.LAUNCHES]?.let { s -> decodeCounts(s) }.orEmpty().toMutableMap()
        counts[key.encode()] = (counts[key.encode()] ?: 0) + 1
        if (counts.size > 200) counts.entries.sortedBy { e -> e.value }.take(counts.size - 200).forEach { e -> counts.remove(e.key) }
        it[K.LAUNCHES] = JSONObject(counts as Map<*, *>).toString()
    }

    private fun decodeCounts(s: String): Map<String, Int> = runCatching {
        val o = JSONObject(s)
        o.keys().asSequence().associateWith { o.getInt(it) }
    }.getOrDefault(emptyMap())

    /** Réglages exportables (sauvegarde JSON). */
    suspend fun exportJson(p: LauncherPrefs): JSONObject = JSONObject().apply {
        put("columns", p.columns); put("iconStyle", p.iconStyle.name); put("largeIcons", p.largeIcons)
        put("glassAlpha", p.glassAlpha.toDouble()); put("tintColor", p.tintColor); put("themeMode", p.themeMode.name)
        put("newAppsOnHome", p.newAppsOnHome); put("badges", p.badges); put("showSearchButton", p.showSearchButton)
        put("wallpaper", if (p.wallpaper == "custom") "aurore" else p.wallpaper)
        put("swipeCenter", p.swipeCenter.name); put("swipeRight", p.swipeRight.name); put("swipeLeft", p.swipeLeft.name)
        put("searchEngine", p.searchEngine)
        put("controlCenter", ControlCenterLayout.encode(p.controlCenter))
    }

    suspend fun importJson(o: JSONObject) {
        store.edit {
            // Fichier importé = donnée externe : chaque valeur est bornée ou vérifiée.
            if (o.has("columns")) it[K.COLUMNS] = o.getInt("columns").coerceIn(3, 6)
            if (o.has("iconStyle")) it[K.ICON_STYLE] = o.getString("iconStyle")
            if (o.has("largeIcons")) it[K.LARGE_ICONS] = o.getBoolean("largeIcons")
            if (o.has("glassAlpha")) it[K.GLASS] = o.getDouble("glassAlpha").toFloat().coerceIn(0.08f, 0.70f)
            if (o.has("tintColor")) it[K.TINT] = o.getInt("tintColor")
            if (o.has("themeMode")) it[CommonKeys.THEME_MODE] = o.getString("themeMode")
            if (o.has("newAppsOnHome")) it[K.NEW_APPS] = o.getBoolean("newAppsOnHome")
            if (o.has("badges")) it[K.BADGES] = o.getBoolean("badges")
            if (o.has("showSearchButton")) it[K.SEARCH_BUTTON] = o.getBoolean("showSearchButton")
            if (o.has("wallpaper")) o.getString("wallpaper").takeIf { w -> w.length < 64 && w.matches(Regex("[a-z0-9_:-]+")) }?.let { w -> it[K.WALLPAPER] = w }
            if (o.has("swipeCenter")) it[K.SWIPE_CENTER] = o.getString("swipeCenter")
            if (o.has("swipeRight")) it[K.SWIPE_RIGHT] = o.getString("swipeRight")
            if (o.has("swipeLeft")) it[K.SWIPE_LEFT] = o.getString("swipeLeft")
            if (o.has("searchEngine")) o.getString("searchEngine").takeIf { e -> e in setOf("google", "duckduckgo", "qwant", "ecosia", "bing") }?.let { e -> it[K.ENGINE] = e }
            if (o.has("controlCenter")) o.getString("controlCenter").takeIf { c -> c.length < 512 }?.let { c -> it[K.CONTROL_CENTER] = ControlCenterLayout.encode(ControlCenterLayout.decode(c)) }
        }
    }
}
