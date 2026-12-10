package fr.librexperia.contacts.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import fr.librexperia.contacts.logic.DisplayOrder
import fr.librexperia.contacts.logic.SortOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.contactsDataStore by preferencesDataStore(name = "contacts_settings")

data class ContactsPrefs(
    val sortOrder: SortOrder = SortOrder.LastName,
    val displayOrder: DisplayOrder = DisplayOrder.FirstLast,
    /** Clé « type|nom » du compte par défaut des nouveaux contacts ; vide = téléphone. */
    val defaultAccountKey: String = "",
)

/** Réglages propres à l'app Contacts (le thème est dans les réglages communs, :core:data). */
class ContactsSettings(private val context: Context) {
    private val sortKey = stringPreferencesKey("sort_order")
    private val displayKey = stringPreferencesKey("display_order")
    private val accountKey = stringPreferencesKey("default_account")

    val prefs: Flow<ContactsPrefs> = context.contactsDataStore.data.map { p ->
        ContactsPrefs(
            sortOrder = p[sortKey]?.let { runCatching { SortOrder.valueOf(it) }.getOrNull() } ?: SortOrder.LastName,
            displayOrder = p[displayKey]?.let { runCatching { DisplayOrder.valueOf(it) }.getOrNull() } ?: DisplayOrder.FirstLast,
            defaultAccountKey = p[accountKey].orEmpty(),
        )
    }

    suspend fun setSortOrder(v: SortOrder) = context.contactsDataStore.edit { it[sortKey] = v.name }
    suspend fun setDisplayOrder(v: DisplayOrder) = context.contactsDataStore.edit { it[displayKey] = v.name }
    suspend fun setDefaultAccount(v: ContactAccount) = context.contactsDataStore.edit { it[accountKey] = v.key }
}
