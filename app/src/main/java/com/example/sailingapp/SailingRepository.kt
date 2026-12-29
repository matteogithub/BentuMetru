package com.example.sailingapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.io.IOException
import java.net.URL
import java.time.Instant
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

interface SailingData {
    fun loadLast(): Snapshot? = null
    fun saveLast(snapshot: Snapshot) {}
    fun getFavorites(): List<LocationItem>
    fun saveFavorites(favorites: List<LocationItem>)
    suspend fun fetchMeteoData(lat: Double, lon: Double): List<ForecastItem>
    suspend fun searchLocation(query: String): List<LocationItem>
    suspend fun getCurrentLocation(): LocationItem?
}

class SailingRepository(private val context: Context) : SailingData {
    private val prefs = context.getSharedPreferences("bentumetru_prefs", Context.MODE_PRIVATE)
    private val FAVORITES_KEY = "favorite_locations"

    override fun getFavorites(): List<LocationItem> {
        val jsonString = prefs.getString(FAVORITES_KEY, null) ?: return emptyList()
        val json = try {
            JSONArray(jsonString)
        } catch (_: JSONException) {
            return emptyList()
        }
        return buildList {
            for (i in 0 until json.length()) {
                val entry = json.optJSONObject(i) ?: continue
                val latitude = entry.optDouble("latitude")
                val longitude = entry.optDouble("longitude")
                val name = entry.optString("name")
                if (name.isBlank() || latitude !in -90.0..90.0 || longitude !in -180.0..180.0) continue
                add(LocationItem(name, entry.optString("region"), entry.optString("country"), latitude, longitude))
            }
        }
    }

    override fun saveFavorites(favorites: List<LocationItem>) {
        val jsonArray = JSONArray()
        favorites.forEach { fav ->
            val obj = JSONObject().apply {
                put("name", fav.name)
                put("region", fav.region)
                put("country", fav.country)
                put("latitude", fav.latitude)
                put("longitude", fav.longitude)
            }
            jsonArray.put(obj)
        }
        prefs.edit { putString(FAVORITES_KEY, jsonArray.toString()) }
    }

    private fun readUrlWithTimeout(urlStr: String): String {
        val connection = URL(urlStr).openConnection() as java.net.HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        return try {
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    override fun loadLast() = ForecastStorage(context).load()
    override fun saveLast(snapshot: Snapshot) = ForecastStorage(context).save(snapshot)

    private fun optionalJson(url: String): JSONObject? = try {
        JSONObject(readUrlWithTimeout(url))
    } catch (_: IOException) {
        null
    } catch (_: JSONException) {
        null
    }

    override suspend fun fetchMeteoData(lat: Double, lon: Double): List<ForecastItem> =
        withContext(Dispatchers.IO) {
            val params = "latitude=$lat&longitude=$lon&timezone=auto&timeformat=unixtime&cell_selection=sea"
            val forecast = "https://api.open-meteo.com/v1/forecast?$params&wind_speed_unit=kn"
            val weatherUrl = "$forecast&forecast_days=5&daily=sunrise,sunset" +
                "&hourly=temperature_2m,wind_speed_10m,wind_gusts_10m,wind_direction_10m,precipitation_probability,weather_code,is_day"
            val sea = async {
                optionalJson("https://marine-api.open-meteo.com/v1/marine?$params&forecast_days=5" +
                    "&hourly=wave_height,wave_period,wave_direction")
            }
            val icon = async {
                if (lat in 34.0..49.0 && lon in 4.0..21.0) {
                    optionalJson("$forecast&forecast_days=4&models=italia_meteo_arpae_icon_2i" +
                        "&hourly=wind_speed_10m,wind_gusts_10m,weather_code")
                } else null
            }
            val weather = JSONObject(readUrlWithTimeout(weatherUrl))
            parseForecast(weather, sea.await(), Instant.now(), lat, lon, icon.await())
        }

    override suspend fun searchLocation(query: String): List<LocationItem> = withContext(Dispatchers.IO) {
        val safeQuery = java.net.URLEncoder.encode(query, "UTF-8")
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$safeQuery&count=5&language=it&format=json"
        val results = JSONObject(readUrlWithTimeout(url)).optJSONArray("results")
            ?: return@withContext emptyList()
        List(results.length()) { index ->
            val item = results.getJSONObject(index)
            LocationItem(
                item.getString("name"),
                item.optString("admin1", ""),
                item.optString("country", ""),
                item.getDouble("latitude"),
                item.getDouble("longitude")
            )
        }
    }

    override suspend fun getCurrentLocation(): LocationItem? {
        val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) return null

        val location = withTimeoutOrNull(12_000) { getFreshLocation(fusedLocationClient) }
            ?: withTimeoutOrNull(3_000) { getLastKnownLocation(fusedLocationClient) }
                ?.takeIf { android.os.SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos in 0..300_000_000_000L }
            ?: return null

        return withContext(Dispatchers.IO) {
            var name = "Posizione Attuale"
            var region = "GPS"
            var country = ""
            try {
                val geocoder = android.location.Geocoder(context, Locale.ITALIAN)
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocation(location.latitude, location.longitude, 1)
                if (!addresses.isNullOrEmpty()) {
                    val address = addresses[0]
                    name = address.locality ?: address.subAdminArea ?: "In mare / Zona non mappata"
                    region = address.adminArea ?: ""
                    country = address.countryName ?: ""
                } else {
                    name = "Lat: ${String.format(Locale.US, "%.4f", location.latitude)}°, Lon: ${String.format(Locale.US, "%.4f", location.longitude)}°"
                    region = "Coordinate"
                }
            } catch (e: Exception) {
                name = "Lat: ${String.format(Locale.US, "%.4f", location.latitude)}°, Lon: ${String.format(Locale.US, "%.4f", location.longitude)}°"
                region = "Coordinate"
            }
            LocationItem(name, region, country, location.latitude, location.longitude)
        }
    }

    private suspend fun getFreshLocation(client: FusedLocationProviderClient): android.location.Location? {
        val cancellationTokenSource = CancellationTokenSource()
        return suspendCancellableCoroutine<android.location.Location?> { continuation ->
            continuation.invokeOnCancellation { cancellationTokenSource.cancel() }
            try {
                client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cancellationTokenSource.token)
                    .addOnCompleteListener { task -> continuation.resume(if (task.isSuccessful) task.result else null) }
            } catch (_: SecurityException) {
                continuation.resume(null)
            }
        }
    }

    private suspend fun getLastKnownLocation(client: FusedLocationProviderClient): android.location.Location? {
        return suspendCancellableCoroutine { continuation ->
            try {
                client.lastLocation.addOnCompleteListener { task ->
                    continuation.resume(if (task.isSuccessful) task.result else null)
                }
            } catch (_: SecurityException) {
                continuation.resume(null)
            }
        }
    }
}
