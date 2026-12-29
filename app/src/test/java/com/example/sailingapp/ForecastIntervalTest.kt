package com.example.sailingapp

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class ForecastIntervalTest {
    private val now = Instant.ofEpochSecond(4000)
    private val weather = JSONObject("""
      {"timezone":"UTC","latitude":0,"longitude":1,
       "daily":{"sunrise":[3800],"sunset":[10800]},
       "hourly":{"time":[3600,7200,10800,18000],
       "wind_speed_10m":[6,8,7,9],"wind_gusts_10m":[23,12,10,14],
       "weather_code":[95,0,1,95],"precipitation_probability":[80,10,15,50]}}
    """)
    private val sea = JSONObject("""{"hourly":{"time":[7200,3600],"wave_height":[0.1,0.2],"wave_direction":[270,180]}}""")
    private val icon = JSONObject("""
        {"hourly":{"time":[3600,7200],"wind_speed_10m":[10,25],"wind_gusts_10m":[13,23],"weather_code":[95,0]}}
    """)

    @Test fun comparisonUsesMatchingEndAndNeverBridgesHoles() {
        val rows = parseForecast(weather, sea, now, 0.0, 0.0, icon).map { it.ratedFor(SailingProfile.CROCIERA) }
        assertEquals(FlagColor.GREEN, rows.first().flagColor)
        assertEquals(FlagColor.RED, rows.first().comparisonFlag)
        assertEquals(10, rows.first().rainProb)
        assertEquals(180, rows.first().waveDirection)
        assertEquals(111.195, rows.first().windDistanceKm!!, .01)
        assertNull(rows[1].comparisonFlag)
        assertNull(rows[2].windGust)
        assertNull(rows[2].weatherCode)
        assertNull(rows[2].rainProb)
        assertNull(rows[2].flagColor)
    }

    @Test fun daylightRequiresWholeIntervalAndIgnoresMissingSolarDataByDefault() {
        val rows = parseForecast(weather, sea, now).map { it.ratedFor(SailingProfile.CROCIERA) }
        assertEquals(1, longestGreenWindow(rows)?.hours)
        assertEquals(2, longestGreenWindow(rows, WindowFilter(true))?.hours)
        weather.remove("daily")
        assertNull(longestGreenWindow(parseForecast(weather, sea, now).map { it.ratedFor(SailingProfile.CROCIERA) }))
    }
}
