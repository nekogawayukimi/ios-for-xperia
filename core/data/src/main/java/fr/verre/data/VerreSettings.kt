package fr.verre.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import fr.verre.design.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Réglages partagés par toutes les apps Verre (chaque app garde sa propre copie). */
val Context.verreDataStore: DataStore<Preferences> by preferencesDataStore(name = "verre_settings")

object CommonKeys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
}

class VerreSettings(private val context: Context) {
    /** Mode sombre par défaut sur toutes les apps (choix d'Idriss). */
    val themeMode: Flow<ThemeMode> = context.verreDataStore.data.map { prefs ->
        prefs[CommonKeys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.Dark
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.verreDataStore.edit { it[CommonKeys.THEME_MODE] = mode.name }
    }
}
