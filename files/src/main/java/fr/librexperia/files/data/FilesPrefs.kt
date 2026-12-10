package fr.librexperia.files.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import fr.librexperia.data.libreDataStore
import fr.librexperia.files.core.SortKey
import fr.librexperia.files.core.SortOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ViewMode { Grid, List }

data class FilesPrefsSnapshot(
    val viewMode: ViewMode = ViewMode.Grid,
    val sort: SortOrder = SortOrder(),
    val showHidden: Boolean = false,
)

/** Préférences d'affichage de Fichiers (dans la copie locale des réglages Libre Xperia). */
class FilesPrefs(private val context: Context) {
    private val VIEW = stringPreferencesKey("files_view_mode")
    private val SORT = stringPreferencesKey("files_sort")
    private val ASC = booleanPreferencesKey("files_sort_ascending")
    private val HIDDEN = booleanPreferencesKey("files_show_hidden")

    val snapshot: Flow<FilesPrefsSnapshot> = context.libreDataStore.data.map { p ->
        FilesPrefsSnapshot(
            viewMode = p[VIEW]?.let { runCatching { ViewMode.valueOf(it) }.getOrNull() } ?: ViewMode.Grid,
            sort = SortOrder(
                key = p[SORT]?.let { runCatching { SortKey.valueOf(it) }.getOrNull() } ?: SortKey.Name,
                ascending = p[ASC] ?: true,
            ),
            showHidden = p[HIDDEN] ?: false,
        )
    }

    suspend fun setViewMode(mode: ViewMode) = context.libreDataStore.edit { it[VIEW] = mode.name }
    suspend fun setSort(order: SortOrder) = context.libreDataStore.edit { it[SORT] = order.key.name; it[ASC] = order.ascending }
    suspend fun setShowHidden(on: Boolean) = context.libreDataStore.edit { it[HIDDEN] = on }
}
