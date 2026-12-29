package com.example.sailingapp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONException

data class SpotWindow(val location: LocationItem, val window: GreenWindow?, val unavailable: Boolean)

data class SailingUiState(
    val boat: Boat = Boat(),
    val includeNight: Boolean = false,
    val offline: Boolean = false,
    val comparing: Boolean = false,
    val matches: List<SpotWindow> = emptyList(),
    val forecastList: List<ForecastItem> = emptyList(),
    val updatedAt: Instant? = null,
    val isLoading: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<LocationItem> = emptyList(),
    val isSearching: Boolean = false,
    val searchFailed: Boolean = false,
    val selectedLocation: LocationItem = LocationItem("Cagliari", "Sardegna", "Italia", 39.21, 9.11),
    val errorMessage: String? = null,
    val favorites: List<LocationItem> = emptyList(),
    val activeProfile: SailingProfile = SailingProfile.CROCIERA
)

class SailingViewModel(
    private val repository: SailingData,
    private val prefs: ProfileStore
) : ViewModel() {
    private val _uiState = MutableStateFlow(SailingUiState(favorites = repository.getFavorites()))
    val uiState = _uiState.asStateFlow()
    private var searchJob: Job? = null
    private var forecastJob: Job? = null
    private var profileChosen = false
    private var nightChosen = false
    private var comparisonJob: Job? = null

    init {
        viewModelScope.launch {
            try {
                val saved = prefs.getActiveProfile()
                val boat = prefs.getBoat()
                val night = prefs.includeNight()
                if (!profileChosen) applyProfile(saved, boat)
                if (!nightChosen) _uiState.update { it.copy(includeNight = night) }
            } catch (_: IOException) {
                _uiState.update { it.copy(errorMessage = "Impostazioni non disponibili.") }
            }
        }
        val cached = repository.loadLast()
        if (cached != null) {
            val rows = cached.remaining(Instant.now())
            _uiState.update { state ->
                state.copy(selectedLocation = cached.spot, updatedAt = cached.saved, offline = rows.isNotEmpty(),
                    forecastList = rows.map { it.ratedFor(state.activeProfile, state.boat) })
            }
        }
        refreshData()
    }

    fun onClockChanged(now: Instant) {
        val state = uiState.value
        val valid = state.forecastList.dropWhile { it.start.toEpochSecond() + 3600 <= now.epochSecond }
        if (valid.size == state.forecastList.size) return
        _uiState.update { it.copy(forecastList = valid) }
        if (!state.isLoading) refreshData()
    }

    fun onSearchQueryChanged(query: String) {
        searchJob?.cancel()
        val term = query.trim()
        _uiState.update {
            it.copy(searchQuery = query, searchResults = emptyList(), isSearching = term.length >= 2, searchFailed = false)
        }
        if (term.length < 2) return
        searchJob = viewModelScope.launch {
            delay(350)
            val results = try {
                repository.searchLocation(term)
            } catch (_: IOException) {
                null
            } catch (_: JSONException) {
                null
            }
            ensureActive()
            _uiState.update {
                it.copy(searchResults = results.orEmpty(), isSearching = false, searchFailed = results == null)
            }
        }
    }

    fun selectLocation(location: LocationItem) {
        onSearchQueryChanged("")
        refreshData(location)
    }

    fun fetchGpsLocation() {
        onSearchQueryChanged("")
        refreshData(null)
    }

    // GPS e caricamento appartengono alla stessa richiesta. Solo l'ultima scelta può aggiornare la UI.
    fun refreshData(target: LocationItem? = uiState.value.selectedLocation) {
        forecastJob?.cancel()
        forecastJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val location = target ?: repository.getCurrentLocation()
            ensureActive()
            if (location == null) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "Posizione non disponibile. Riprova con il GPS o cerca una località.") }
                return@launch
            }
            _uiState.update {
                if (it.selectedLocation == location) it
                else it.copy(selectedLocation = location, forecastList = emptyList(), updatedAt = null, offline = false)
            }
            val forecasts = download(location)
            ensureActive()
            if (forecasts.isNullOrEmpty()) {
                val cached = repository.loadLast()?.takeIf { location.isSameSpot(it.spot) }
                val rows = cached?.remaining(Instant.now()).orEmpty()
                _uiState.update { state ->
                    if (state.forecastList.isEmpty() && cached != null && rows.isNotEmpty()) {
                        state.copy(selectedLocation = cached.spot, updatedAt = cached.saved, offline = true,
                            forecastList = rows.map { it.ratedFor(state.activeProfile, state.boat) },
                            isLoading = false, errorMessage = "Aggiornamento fallito. Ultima previsione salvata.")
                    } else state.copy(
                        isLoading = false, offline = state.forecastList.isNotEmpty(),
                        errorMessage = if (forecasts == null) "Aggiornamento non riuscito. Controlla la connessione."
                            else "Nessuna previsione disponibile per le prossime ore."
                    )
                }
            } else {
                val now = Instant.now()
                _uiState.update { state ->
                    state.copy(
                        forecastList = forecasts.map { it.ratedFor(state.activeProfile, state.boat) },
                        updatedAt = now, isLoading = false, offline = false
                    )
                }
                repository.saveLast(Snapshot(location, now, forecasts))
            }
        }
    }

    private suspend fun download(location: LocationItem) = try {
        repository.fetchMeteoData(location.latitude, location.longitude)
    } catch (_: IOException) {
        null
    } catch (_: JSONException) {
        emptyList()
    } catch (_: java.time.DateTimeException) {
        emptyList()
    }

    fun clearComparison() {
        comparisonJob?.cancel()
        _uiState.update { it.copy(matches = emptyList(), comparing = false) }
    }

    fun compareFavorites(filter: WindowFilter) {
        clearComparison()
        val state = uiState.value
        comparisonJob = viewModelScope.launch {
            _uiState.update { it.copy(comparing = true) }
            val slots = Semaphore(2)
            val result = state.favorites.map { spot ->
                async {
                    val rows = slots.withPermit { download(spot) }.orEmpty()
                        .map { it.ratedFor(state.activeProfile, state.boat) }
                    SpotWindow(spot, longestGreenWindow(rows, filter), rows.none { it.flagColor != null })
                }
            }.awaitAll().sortedWith(compareByDescending<SpotWindow> { it.window?.hours ?: 0 }
                .thenBy { it.window?.start?.toInstant() })
            ensureActive()
            _uiState.update { it.copy(matches = result, comparing = false) }
        }
    }

    fun setNight(enabled: Boolean) {
        nightChosen = true
        _uiState.update { it.copy(includeNight = enabled) }
        viewModelScope.launch {
            try { prefs.setNight(enabled) } catch (_: IOException) {
                _uiState.update { it.copy(errorMessage = "Filtro attivo solo per questa sessione.") }
            }
        }
    }

    fun saveCurrentLocationAsFavorite(customName: String) {
        val current = uiState.value.selectedLocation
        if (customName.isBlank() || uiState.value.favorites.any { it.isSameSpot(current) }) return
        updateFavorites(uiState.value.favorites + current.copy(name = customName.trim()))
    }

    fun removeCurrentLocationFromFavorites() {
        updateFavorites(uiState.value.favorites.filterNot { it.isSameSpot(uiState.value.selectedLocation) })
    }

    private fun updateFavorites(favorites: List<LocationItem>) {
        repository.saveFavorites(favorites)
        _uiState.update { it.copy(favorites = favorites) }
    }

    fun changeProfile(newProfile: SailingProfile, boat: Boat = uiState.value.boat) {
        profileChosen = true
        applyProfile(newProfile, boat)
        viewModelScope.launch {
            try {
                prefs.saveActiveProfile(newProfile, boat)
            } catch (_: IOException) {
                _uiState.update { it.copy(errorMessage = "Profilo attivo solo per questa sessione.") }
            }
        }
    }

    private fun applyProfile(profile: SailingProfile, boat: Boat) {
        clearComparison()
        _uiState.update { state ->
            state.copy(activeProfile = profile, boat = boat, forecastList = state.forecastList.map { it.ratedFor(profile, boat) })
        }
    }
}
