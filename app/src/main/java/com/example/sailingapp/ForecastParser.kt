package com.example.sailingapp

import org.json.JSONArray
import org.json.JSONObject
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

private fun JSONArray?.number(i: Int): Double? =
    (this?.opt(i) as? Number)?.toDouble()?.takeIf { it.isFinite() }

private fun JSONArray?.integer(i: Int): Int? =
    number(i)?.takeIf { it == it.toInt().toDouble() }?.toInt()

private fun JSONObject.forecastZone(): ZoneId = try {
    ZoneId.of(getString("timezone"))
} catch (_: DateTimeException) {
    ZoneOffset.ofTotalSeconds(getInt("utc_offset_seconds"))
}

internal fun parseForecast(weather: JSONObject, marine: JSONObject?, now: Instant): List<ForecastItem> {
    val zone = weather.forecastZone()
    val air = weather.getJSONObject("hourly")
    val sea = marine?.optJSONObject("hourly")
    val seaTimes = sea?.optJSONArray("time")
    // Le due serie possono avere inizio e copertura diversi.
    val seaIndex = buildMap {
        if (seaTimes != null) {
            for (i in 0 until seaTimes.length()) {
                (seaTimes.opt(i) as? Number)?.let { put(it.toLong(), i) }
            }
        }
    }
    val times = air.getJSONArray("time")
    val speed = air.getJSONArray("wind_speed_10m")
    val gust = air.getJSONArray("wind_gusts_10m")
    val direction = air.optJSONArray("wind_direction_10m")
    val rain = air.optJSONArray("precipitation_probability")
    val code = air.optJSONArray("weather_code")
    val temperature = air.optJSONArray("temperature_2m")
    val height = sea?.optJSONArray("wave_height")
    val period = sea?.optJSONArray("wave_period")
    val firstHour = now.epochSecond - now.epochSecond % 3600
    return buildList {
        for (i in 0 until times.length()) {
            val timestamp = times.getLong(i)
            if (timestamp !in firstHour until firstHour + 72 * 3600) continue
            val j = seaIndex[timestamp]
            add(
                ForecastItem(
                    start = Instant.ofEpochSecond(timestamp).atZone(zone),
                    windSpeed = speed.number(i)?.takeIf { it >= 0 } ?: continue,
                    windGust = gust.number(i)?.takeIf { it >= 0 } ?: continue,
                    windDirDegrees = direction.integer(i)?.takeIf { it in 0..360 },
                    wave = j?.let { height.number(it) }?.takeIf { it >= 0 },
                    wavePeriod = j?.let { period.number(it) }?.takeIf { it > 0 },
                    rainProb = rain.integer(i)?.takeIf { it in 0..100 },
                    temperature = temperature.number(i),
                    weatherCode = code.integer(i)?.takeIf { it in 0..99 }
                )
            )
        }
    }
}
