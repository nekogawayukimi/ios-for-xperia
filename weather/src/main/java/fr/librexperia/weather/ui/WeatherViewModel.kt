package fr.librexperia.weather.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.librexperia.data.LibreSettings
import fr.librexperia.design.ThemeMode
import fr.librexperia.weather.data.Forecast
import fr.librexperia.weather.data.LocationProvider
import fr.librexperia.weather.data.Place
import fr.librexperia.weather.data.TemperatureUnit
import fr.librexperia.weather.data.WeatherRepository
import fr.librexperia.weather.widget.WeatherWidgets
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** État de l'écran de recherche de ville. */
data class SearchState(val query: String = "", val results: List<Place> = emptyList(), val searching: Boolean = false, val failed: Boolean = false)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class WeatherViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = WeatherRepository.get(app)
    private val store = repo.store
    private val location = LocationProvider(app)
    private val settings = LibreSettings(app)

    val places: StateFlow<List<Place>?> = store.places.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val unit: StateFlow<TemperatureUnit> = store.unit.stateIn(viewModelScope, SharingStarted.Eagerly, TemperatureUnit.Celsius)
    val alerts: StateFlow<Boolean> = store.alertsEnabled.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val themeMode: StateFlow<ThemeMode> = settings.themeMode.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.Dark)

    private val _forecasts = MutableStateFlow<Map<String, Forecast>>(emptyMap())
    val forecasts: StateFlow<Map<String, Forecast>> = _forecasts.asStateFlow()

    private val _loading = MutableStateFlow<Set<String>>(emptySet())
    val loading: StateFlow<Set<String>> = _loading.asStateFlow()

    private val _errors = MutableStateFlow<Set<String>>(emptySet())
    val errors: StateFlow<Set<String>> = _errors.asStateFlow()

    private val _locating = MutableStateFlow(false)
    val locating: StateFlow<Boolean> = _locating.asStateFlow()

    private val query = MutableStateFlow("")
    private val _search = MutableStateFlow(SearchState())
    val search: StateFlow<SearchState> = _search.asStateFlow()

    /** Ville ouverte depuis la recherche, pas encore ajoutée. */
    private val _preview = MutableStateFlow<Place?>(null)
    val preview: StateFlow<Place?> = _preview.asStateFlow()

    init {
        viewModelScope.launch {
            store.places.collect { list -> list.forEach { load(it, force = false) } }
        }
        viewModelScope.launch {
            query.debounce(300).flatMapLatest { q ->
                flow {
                    if (q.trim().length < 2) {
                        emit(SearchState(q))
                    } else {
                        emit(_search.value.copy(query = q, searching = true, failed = false))
                        val result = runCatching { repo.search(q) }
                        emit(SearchState(q, result.getOrDefault(emptyList()), searching = false, failed = result.isFailure))
                    }
                }
            }.collect { s -> _search.value = s }
        }
        viewModelScope.launch {
            if (location.hasPermission() && store.useLocation.first()) updateLocation()
        }
    }

    private fun load(place: Place, force: Boolean) {
        val key = place.id
        if (key in _loading.value) return
        viewModelScope.launch {
            if (key !in _forecasts.value) repo.cached(place)?.let { f -> _forecasts.update { it + (key to f) } }
            _loading.update { it + key }
            val result = repo.forecast(place, force)
            result.getOrNull()?.let { f -> _forecasts.update { it + (key to f) } }
            _errors.update { if (result.isFailure) it + key else it - key }
            _loading.update { it - key }
            if (result.isSuccess && force) WeatherWidgets.updateAll(getApplication())
        }
    }

    fun refresh(place: Place) {
        load(place, force = true)
    }

    fun onLocationPermission(granted: Boolean) {
        if (granted) viewModelScope.launch { updateLocation() }
    }

    fun hasLocationPermission(): Boolean = location.hasPermission()

    private suspend fun updateLocation() {
        _locating.value = true
        try {
            location.currentPlace()?.let { store.setCurrentLocation(it) }
        } finally {
            _locating.value = false
        }
    }

    fun setQuery(q: String) {
        _search.update { it.copy(query = q) }
        query.value = q
    }

    fun openPreview(place: Place) {
        _preview.value = place
        load(place, force = false)
    }

    fun closePreview() {
        _preview.value = null
    }

    fun addPreview() {
        val p = _preview.value ?: return
        viewModelScope.launch {
            store.addPlace(p)
            _preview.value = null
            setQuery("")
            WeatherWidgets.updateAll(getApplication())
        }
    }

    fun remove(place: Place) {
        viewModelScope.launch {
            store.removePlace(place.id)
            if (!place.isCurrentLocation) repo.clearCache(place)
            WeatherWidgets.updateAll(getApplication())
        }
    }

    fun move(from: Int, to: Int) {
        viewModelScope.launch {
            val list = store.currentPlaces().toMutableList()
            if (from !in list.indices || to !in list.indices) return@launch
            list.add(to, list.removeAt(from))
            store.setPlaces(list)
            WeatherWidgets.updateAll(getApplication())
        }
    }

    fun setUnit(u: TemperatureUnit) {
        viewModelScope.launch {
            store.setUnit(u)
            WeatherWidgets.updateAll(getApplication())
        }
    }

    fun setAlerts(enabled: Boolean) {
        viewModelScope.launch { store.setAlerts(enabled) }
    }

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }
}
