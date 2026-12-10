package fr.librexperia.contacts

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.librexperia.contacts.data.ContactAccount
import fr.librexperia.contacts.data.ContactsPrefs
import fr.librexperia.contacts.data.ContactsRepository
import fr.librexperia.contacts.data.ContactsSettings
import fr.librexperia.contacts.logic.ContactIndex
import fr.librexperia.contacts.logic.ContactSection
import fr.librexperia.contacts.logic.ContactSummary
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ListState(
    val loaded: Boolean = false,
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

    val themeMode: StateFlow<ThemeMode?> = libreSettings.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val prefs: StateFlow<ContactsPrefs> = settings.prefs
        .stateIn(viewModelScope, SharingStarted.Eagerly, ContactsPrefs())

    private val changes = permission.flatMapLatest { granted ->
        if (granted) repository.changes().debounce(150) else emptyFlow()
    }

    /** Tous les contacts (null tant que la première lecture n'est pas finie). */
    val contacts: StateFlow<List<ContactSummary>?> = changes
        .mapLatest { runCatching { repository.loadSummaries() }.getOrDefault(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val profile: StateFlow<ContactSummary?> = changes
        .mapLatest { repository.loadProfile() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val list: StateFlow<ListState> = combine(contacts, query, prefs.map { it.sortOrder }) { all, q, order ->
        if (all == null) {
            ListState()
        } else {
            ListState(true, all.size, ContactIndex.sections(ContactIndex.filter(all, q), order))
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, ListState())

    val duplicates: StateFlow<List<List<ContactSummary>>> = contacts
        .flatMapLatest { flowOf(ContactIndex.duplicateGroups(it.orEmpty())) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val accounts = MutableStateFlow(listOf(ContactAccount.Phone))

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
