package fr.librexperia.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import fr.librexperia.design.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Réglages partagés par toutes les apps Libre Xperia (chaque app garde sa propre copie). */
val Context.libreDataStore: DataStore<Preferences> by preferencesDataStore(name = "libre_settings")

object CommonKeys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
}

class LibreSettings(private val context: Context) {
    /** Mode sombre par défaut sur toutes les apps (choix d'Idriss). */
    val themeMode: Flow<ThemeMode> = context.libreDataStore.data.map { prefs ->
        prefs[CommonKeys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.Dark
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.libreDataStore.edit { it[CommonKeys.THEME_MODE] = mode.name }
    }
}
