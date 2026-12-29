package com.example.sailingapp

import android.content.Context
import androidx.core.content.edit
import java.time.Instant
import java.time.ZonedDateTime
import org.json.JSONArray
import org.json.JSONObject

data class Snapshot(val spot: LocationItem, val saved: Instant, val rows: List<ForecastItem>) {
    fun remaining(now: Instant) = rows.filter { it.start.toEpochSecond() + 3600 > now.epochSecond }

    // Solo dati grezzi. Colori e fasce si ricalcolano con il profilo attivo.
    fun encode(): String {
        val hours = JSONArray()
        for (r in rows) {
            hours.put(JSONObject().apply {
                put("start", r.start.toString())
                put("wind", r.windSpeed)
                put("gust", r.windGust)
                put("direction", r.windDirDegrees)
                put("wave", r.wave)
                put("period", r.wavePeriod)
                put("rain", r.rainProb)
                put("temp", r.temperature)
                put("code", r.weatherCode)
                put("light", r.daylight)
                put("waveDir", r.waveDirection)
                put("windKm", r.windDistanceKm)
                put("seaKm", r.marineDistanceKm)
                r.comparison?.let {
                    put("altWind", it.wind)
                    put("altGust", it.gust)
                    put("altCode", it.code)
                }
            })
        }
        return JSONObject().apply {
            put("saved", saved.toString())
            put("name", spot.name)
            put("region", spot.region)
            put("country", spot.country)
            put("lat", spot.latitude)
            put("lon", spot.longitude)
            put("hours", hours)
        }.toString()
    }

    companion object {
        fun decode(raw: String): Snapshot? = try {
            val obj = JSONObject(raw)
            val spot = LocationItem(obj.getString("name"), obj.getString("region"), obj.getString("country"),
                obj.getDouble("lat"), obj.getDouble("lon"))
            val hours = obj.getJSONArray("hours")
            Snapshot(spot, Instant.parse(obj.getString("saved")), List(hours.length()) { i ->
                val r = hours.getJSONObject(i)
                fun number(key: String) = (r.opt(key) as? Number)?.toDouble()?.takeIf { it.isFinite() }
                ForecastItem(
                    start = ZonedDateTime.parse(r.getString("start")),
                    windSpeed = r.getDouble("wind"), windGust = number("gust"),
                    windDirDegrees = number("direction")?.toInt(),
                    wave = number("wave"), wavePeriod = number("period"),
                    rainProb = number("rain")?.toInt(), temperature = number("temp"),
                    weatherCode = number("code")?.toInt(), daylight = r.opt("light") as? Boolean,
                    waveDirection = number("waveDir")?.toInt(), windDistanceKm = number("windKm"),
                    marineDistanceKm = number("seaKm"),
                    comparison = number("altWind")?.let {
                        ComparisonWeather(it, r.getDouble("altGust"), r.getInt("altCode"))
                    }
                )
            })
        } catch (_: org.json.JSONException) {
            null
        } catch (_: java.time.DateTimeException) {
            null
        }
    }
}

class ForecastStorage(private val context: Context) {
    private val cache = context.getSharedPreferences("last_forecast", Context.MODE_PRIVATE)
    fun load() = cache.getString("snapshot", null)?.let(Snapshot::decode)
    fun save(snapshot: Snapshot) {
        cache.edit { putString("snapshot", snapshot.encode()) }
        updateOutlook(context)
    }
}
