package fr.librexperia.contacts

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.librexperia.contacts.data.ContactAccount
import fr.librexperia.contacts.data.ContactGroup
import fr.librexperia.contacts.data.ContactsPrefs
import fr.librexperia.contacts.data.ContactsRepository
import fr.librexperia.contacts.data.ContactsSettings
import fr.librexperia.contacts.logic.ContactIndex
import fr.librexperia.contacts.logic.ContactSection
import fr.librexperia.contacts.logic.ContactSummary
import fr.librexperia.contacts.logic.ListFilter
import fr.librexperia.data.LibreSettings
import fr.librexperia.design.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ListState(
    val loaded: Boolean = false,
    /** Nombre de fiches dans le filtre courant (avant recherche). */
    val total: Int = 0,
    val sections: List<ContactSection> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class ContactsViewModel(app: Application) : AndroidViewModel(app) {
    val repository = ContactsRepository(app)
    val settings = ContactsSettings(app)
    private val libreSettings = LibreSettings(app)

    private val permission = MutableStateFlow(hasReadPermission())
    val hasPermission: StateFlow<Boolean> = permission

    val query = MutableStateFlow("")

    /** Liste affichée : toutes, favoris, un compte ou une liste (groupe). */
    val filter = MutableStateFlow<ListFilter>(ListFilter.All)

    val themeMode: StateFlow<ThemeMode?> = libreSettings.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val prefs: StateFlow<ContactsPrefs> = settings.prefs
        .stateIn(viewModelScope, SharingStarted.Eagerly, ContactsPrefs())

    private val changes = permission.flatMapLatest { granted ->
        if (granted) repository.changes().debounce(150) else emptyFlow()
    }.shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    /** Tous les contacts (null tant que la première lecture n'est pas finie). */
    val contacts: StateFlow<List<ContactSummary>?> = changes
        .mapLatest { runCatching { repository.loadSummaries() }.getOrDefault(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val profile: StateFlow<ContactSummary?> = changes
        .mapLatest { repository.loadProfile() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val list: StateFlow<ListState> = combine(contacts, query, prefs.map { it.sortOrder }, filter) { all, q, order, f ->
        if (all == null) {
            ListState()
        } else {
            val inFilter = all.filter { f.accepts(it) }
            ListState(true, inFilter.size, ContactIndex.sections(ContactIndex.filter(inFilter, q), order))
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, ListState())

    val duplicates: StateFlow<List<List<ContactSummary>>> = contacts
        .flatMapLatest { flowOf(ContactIndex.duplicateGroups(it.orEmpty())) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val accounts = MutableStateFlow(listOf(ContactAccount.Phone))

    /** Listes (groupes) de tous les comptes, relues à chaque changement de la base. */
    val groups: StateFlow<List<ContactGroup>> = changes
        .mapLatest { runCatching { repository.groups() }.getOrDefault(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        refreshAccounts()
    }

    fun refreshPermission() {
        permission.value = hasReadPermission()
        refreshAccounts()
    }

    fun refreshAccounts() {
        if (!hasReadPermission()) return
        viewModelScope.launch {
            accounts.value = runCatching { repository.writableAccounts() }.getOrDefault(listOf(ContactAccount.Phone))
        }
    }

    fun defaultAccount(): ContactAccount {
        val key = prefs.value.defaultAccountKey
        return accounts.value.firstOrNull { it.key == key } ?: accounts.value.firstOrNull() ?: ContactAccount.Phone
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { libreSettings.setThemeMode(mode) }
    }

    private fun hasReadPermission(): Boolean =
        getApplication<Application>().checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
}
