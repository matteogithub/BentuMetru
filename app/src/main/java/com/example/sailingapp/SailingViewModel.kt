package com.example.sailingapp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONException

data class SailingUiState(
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

    init {
        viewModelScope.launch {
            val saved = try {
                prefs.getActiveProfile()
            } catch (_: IOException) {
                SailingProfile.CROCIERA
            }
            if (!profileChosen) applyProfile(saved)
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
                else it.copy(selectedLocation = location, forecastList = emptyList(), updatedAt = null)
            }
            val forecasts = try {
                repository.fetchMeteoData(location.latitude, location.longitude)
            } catch (_: IOException) {
                null
            } catch (_: JSONException) {
                emptyList()
            } catch (_: java.time.DateTimeException) {
                emptyList()
            }
            ensureActive()
            _uiState.update { state ->
                if (forecasts.isNullOrEmpty()) {
                    state.copy(
                        isLoading = false,
                        errorMessage = if (forecasts == null) "Aggiornamento non riuscito. Controlla la connessione."
                            else "Nessuna previsione disponibile per le prossime ore."
                    )
                } else {
                    state.copy(
                        forecastList = forecasts.map { it.ratedFor(state.activeProfile) },
                        updatedAt = Instant.now(),
                        isLoading = false
                    )
                }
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

    fun changeProfile(newProfile: SailingProfile) {
        profileChosen = true
        applyProfile(newProfile)
        viewModelScope.launch {
            try {
                prefs.saveActiveProfile(newProfile)
            } catch (_: IOException) {
                _uiState.update { it.copy(errorMessage = "Profilo attivo solo per questa sessione.") }
            }
        }
    }

    private fun applyProfile(profile: SailingProfile) {
        _uiState.update { state ->
            state.copy(activeProfile = profile, forecastList = state.forecastList.map { it.ratedFor(profile) })
        }
    }
}
