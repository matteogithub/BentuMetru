package com.example.sailingapp

import java.io.IOException
import java.time.ZonedDateTime
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SailingViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val destination = LocationItem("Alghero", "", "Italia", 40.55, 8.32)
    private val hour = ForecastItem(ZonedDateTime.now(), 12.0, 18.0, 25, 0.3, 5.0, 0, 18.0, 0)
    private var fetch: suspend (Double) -> List<ForecastItem> = { listOf(hour) }
    private var search: suspend (String) -> List<LocationItem> = { emptyList() }
    private var last: Snapshot? = null
    private var spots = emptyList<LocationItem>()
    private val data = object : SailingData {
        override fun getFavorites() = spots
        override fun loadLast() = last
        override fun saveFavorites(favorites: List<LocationItem>) {}
        override suspend fun getCurrentLocation(): LocationItem? = null
        override suspend fun searchLocation(query: String) = search(query)
        override suspend fun fetchMeteoData(lat: Double, lon: Double) = fetch(lat)
    }
    private val prefs = object : ProfileStore {
        override suspend fun getActiveProfile() = SailingProfile.CROCIERA
        override suspend fun saveActiveProfile(profile: SailingProfile, boat: Boat) {}
    }

    @Before fun setup() = Dispatchers.setMain(dispatcher)
    @After fun reset() = Dispatchers.resetMain()

    @Test fun failedRefreshKeepsOnlySameLocationResults() = runTest(dispatcher) {
        val model = SailingViewModel(data, prefs)
        runCurrent()
        val previous = model.uiState.value
        assertTrue(previous.forecastList.isNotEmpty())
        fetch = { throw IOException() }
        model.refreshData()
        runCurrent()
        assertEquals(previous.forecastList, model.uiState.value.forecastList)
        assertEquals(previous.updatedAt, model.uiState.value.updatedAt)
        model.selectLocation(destination)
        runCurrent()
        val failed = model.uiState.value
        assertEquals(destination, failed.selectedLocation)
        assertTrue(failed.forecastList.isEmpty())
        assertNull(failed.updatedAt)
        assertNotNull(failed.errorMessage)
        assertFalse(failed.isLoading)
    }

    @Test fun lateResultCannotOverwriteNewLocation() = runTest(dispatcher) {
        fetch = { lat ->
            if (lat != destination.latitude) withContext(NonCancellable) { delay(1000) }
            listOf(hour.copy(temperature = lat))
        }
        val model = SailingViewModel(data, prefs)
        runCurrent()
        model.selectLocation(destination)
        advanceUntilIdle()
        assertEquals(destination.latitude, model.uiState.value.forecastList.single().temperature!!, 0.001)
    }

    @Test fun searchCancelsStaleResultsAndDistinguishesErrors() = runTest(dispatcher) {
        val model = SailingViewModel(data, prefs)
        search = {
            if (it == "Alg") withContext(NonCancellable) { delay(1500) } else throw IOException()
            listOf(destination)
        }
        model.onSearchQueryChanged("Alg")
        advanceTimeBy(500)
        model.onSearchQueryChanged("Alghero")
        advanceUntilIdle()
        assertTrue(model.uiState.value.searchFailed)
        assertTrue(model.uiState.value.searchResults.isEmpty())
        model.onSearchQueryChanged("")
        assertFalse(model.uiState.value.isSearching)
        assertFalse(model.uiState.value.searchFailed)
    }

    @Test fun returningOfflineAfterAnHourRemovesExpiredRows() = runTest(dispatcher) {
        val later = hour.copy(start = hour.start.plusHours(1))
        fetch = { listOf(hour, later) }
        val model = SailingViewModel(data, prefs)
        runCurrent()
        fetch = { throw IOException() }
        model.onClockChanged(later.start.toInstant())
        runCurrent()
        assertEquals(later.start, model.uiState.value.forecastList.single().start)
        assertNotNull(model.uiState.value.errorMessage)
    }

    @Test fun profileChangesRefreshRatingsLocally() = runTest(dispatcher) {
        val model = SailingViewModel(data, prefs)
        runCurrent()
        assertEquals(FlagColor.YELLOW, model.uiState.value.forecastList.single().flagColor)
        fetch = { error("Unexpected network request") }
        model.changeProfile(SailingProfile.PRUDENTE)
        assertEquals(FlagColor.RED, model.uiState.value.forecastList.single().flagColor)
        model.changeProfile(SailingProfile.SPORTIVO)
        assertEquals(FlagColor.GREEN, model.uiState.value.forecastList.single().flagColor)
    }

    @Test fun startupOfflineShowsLastLocationWithoutMixingCoordinates() = runTest(dispatcher) {
        last = Snapshot(destination, hour.start.toInstant(), listOf(hour))
        fetch = { throw IOException() }
        val model = SailingViewModel(data, prefs)
        runCurrent()
        assertTrue(model.uiState.value.offline)
        assertEquals(destination, model.uiState.value.selectedLocation)
        assertEquals(last!!.saved, model.uiState.value.updatedAt)
        model.selectLocation(SailingUiState().selectedLocation)
        runCurrent()
        assertTrue(model.uiState.value.forecastList.isEmpty())
    }

    @Test fun compareReturnsWindowsInOrderWithoutReplacingMainForecast() = runTest(dispatcher) {
        spots = listOf(destination, SailingUiState().selectedLocation)
        val model = SailingViewModel(data, prefs)
        runCurrent()
        val previous = model.uiState.value.forecastList
        fetch = { lat ->
            if (lat != destination.latitude) throw IOException()
            List(5) { hour.copy(start = hour.start.withHour(9).withMinute(0).plusHours(it.toLong()),
                windGust = 12.0, daylight = true) }
        }
        model.compareFavorites(WindowFilter(false, 9, 12, 3))
        advanceUntilIdle()
        assertEquals(3, model.uiState.value.matches.first().window?.hours)
        assertTrue(model.uiState.value.matches.last().unavailable)
        assertEquals(previous, model.uiState.value.forecastList)
    }

    @Test fun csvOmitsLocationAndUsesCurrentRatings() = runTest(dispatcher) {
        val model = SailingViewModel(data, prefs)
        runCurrent()
        val csv = model.uiState.value.validationCsv()
        assertFalse(csv.contains("Cagliari"))
        assertFalse(csv.contains("39.21"))
        assertTrue(csv.contains(",YELLOW,"))
        val columns = csv.lines()[0].split(",")
        val values = csv.lines()[1].split(",")
        assertEquals(columns.size, values.size)
        val fields = columns.zip(values).toMap()
        assertEquals("YELLOW", fields["v2"])
        assertEquals("Raffiche", fields["cause"])
        assertEquals(BuildConfig.VERSION_NAME, fields["version"])
    }
}
