package com.example.sailingapp

import org.json.JSONArray
import org.json.JSONObject
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.*

private fun JSONArray?.number(i: Int): Double? =
    (this?.opt(i) as? Number)?.toDouble()?.takeIf { it.isFinite() }

private fun JSONArray?.integer(i: Int): Int? =
    number(i)?.takeIf { it == it.toInt().toDouble() }?.toInt()

private fun JSONObject.forecastZone(): ZoneId = try {
    ZoneId.of(getString("timezone"))
} catch (_: DateTimeException) {
    ZoneOffset.ofTotalSeconds(getInt("utc_offset_seconds"))
}

internal fun distanceKm(lat: Double, lon: Double, otherLat: Double, otherLon: Double): Double {
    val dy = Math.toRadians(otherLat - lat)
    val dx = Math.toRadians(otherLon - lon)
    val h = sin(dy / 2).pow(2) + cos(Math.toRadians(lat)) * cos(Math.toRadians(otherLat)) * sin(dx / 2).pow(2)
    return 12742 * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

private fun JSONObject.distanceFrom(lat: Double?, lon: Double?): Double? {
    if (lat == null || lon == null) return null
    val y = optDouble("latitude")
    val x = optDouble("longitude")
    if (y !in -90.0..90.0 || x !in -180.0..180.0) return null
    return distanceKm(lat, lon, y, x)
}

private fun JSONObject?.timeIndex(): Map<Long, Int> = buildMap {
    val times = this@timeIndex?.optJSONArray("time") ?: return@buildMap
    for (i in 0 until times.length()) (times.opt(i) as? Number)?.let { put(it.toLong(), i) }
}

internal fun parseForecast(
    weather: JSONObject, marine: JSONObject?, now: Instant,
    lat: Double? = null, lon: Double? = null, icon: JSONObject? = null
): List<ForecastItem> {
    val zone = weather.forecastZone()
    val air = weather.getJSONObject("hourly")
    val sea = marine?.optJSONObject("hourly")
    val alternative = icon?.optJSONObject("hourly")
    val secondary = alternative.timeIndex()
    val seaIndex = sea.timeIndex()
    val windDistance = weather.distanceFrom(lat, lon)
    val seaDistance = marine?.distanceFrom(lat, lon)
    val sun = weather.optJSONObject("daily")
    val rises = sun?.optJSONArray("sunrise")
    val sets = sun?.optJSONArray("sunset")
    val day = air.optJSONArray("is_day")
    val intervals = (0 until (rises?.length() ?: 0)).mapNotNull { i ->
        val rise = rises.number(i)?.toLong()
        val set = sets.number(i)?.toLong()
        if (rise == null || set == null || set <= rise) null else rise..set
    }
    val waveDirection = sea?.optJSONArray("wave_direction")
    val speed = air.getJSONArray("wind_speed_10m")
    val gust = air.optJSONArray("wind_gusts_10m")
    val direction = air.optJSONArray("wind_direction_10m")
    val rain = air.optJSONArray("precipitation_probability")
    val code = air.optJSONArray("weather_code")
    val temperature = air.optJSONArray("temperature_2m")
    val height = sea?.optJSONArray("wave_height")
    val period = sea?.optJSONArray("wave_period")
    val index = air.timeIndex()
    return buildList {
        for ((timestamp, i) in index.toSortedMap()) {
            if (timestamp <= now.epochSecond - 3600 || timestamp > now.epochSecond + 71 * 3600) continue
            val j = seaIndex[timestamp]
            // Raffiche, probabilità e fenomeni descrivono l’ora terminata al timestamp.
            val end = timestamp + 3600
            val k = index[end]
            val alt = secondary[timestamp]?.let { from ->
                val until = secondary[end] ?: return@let null
                ComparisonWeather(
                    alternative?.optJSONArray("wind_speed_10m").number(from)?.takeIf { it >= 0 } ?: return@let null,
                    alternative?.optJSONArray("wind_gusts_10m").number(until)?.takeIf { it >= 0 } ?: return@let null,
                    alternative?.optJSONArray("weather_code").integer(until)?.takeIf { it in 0..99 } ?: return@let null
                )
            }
            val daytime = when {
                intervals.any { timestamp >= it.first && end <= it.last } -> true
                day.integer(i) == 0 -> false
                k != null && day.integer(i) == 1 -> day.integer(k) == 1
                else -> null
            }
            add(
                ForecastItem(
                    start = Instant.ofEpochSecond(timestamp).atZone(zone),
                    windSpeed = speed.number(i)?.takeIf { it >= 0 } ?: continue,
                    windGust = k?.let { gust.number(it) }?.takeIf { it >= 0 },
                    windDirDegrees = direction.integer(i)?.takeIf { it in 0..360 },
                    wave = j?.let { height.number(it) }?.takeIf { it >= 0 },
                    wavePeriod = j?.let { period.number(it) }?.takeIf { it > 0 },
                    rainProb = k?.let { rain.integer(it) }?.takeIf { it in 0..100 },
                    temperature = temperature.number(i),
                    weatherCode = k?.let { code.integer(it) }?.takeIf { it in 0..99 },
                    daylight = daytime,
                    waveDirection = j?.let { waveDirection.integer(it) }?.takeIf { it in 0..360 },
                    windDistanceKm = windDistance, marineDistanceKm = seaDistance, comparison = alt
                )
            )
        }
    }
}
