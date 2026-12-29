package com.example.sailingapp

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class ForecastParserTest {
    private val now = Instant.parse("2026-10-25T00:37:00Z")
    private val t = now.epochSecond - 37 * 60
    private val profile = SailingProfile.CROCIERA
    private val air = JSONObject("""
        {"timezone":"Europe/Rome","hourly":{
          "time":[${t-3600},$t,${t+3600},${t+7200},${t+72*3600}],
          "wind_speed_10m":[10,10,10,10,10],"wind_gusts_10m":[7,8,12,14,20],
          "wind_direction_10m":[0,315,null,-80,0],"weather_code":[0,95,1,95,0],
          "is_day":[1,1,1,1,0],"precipitation_probability":[0,10,15,null,0]
        }}
    """)
    private val sea = JSONObject("""
        {"hourly":{"time":[$t,${t+3600},${t+7200}],
          "wave_height":[0.3,0.5,0.6],"wave_period":[4,5,null]}}
    """)

    @Test fun currentHourIncludedAndSeaJoinedByInstant() {
        val items = parseForecast(air, sea, now).map { it.ratedFor(profile) }
        assertEquals(3, items.size)
        assertEquals(12.0, items.first().windGust!!, 0.001)
        assertEquals(15, items.first().rainProb)
        assertNull(items.last().windGust)
        assertNull(items.last().weatherCode)
        assertEquals(t, items.first().start.toEpochSecond())
        assertEquals(0.3, items.first().wave!!, 0.001)
        assertEquals(FlagColor.GREEN, items.first().flagColor)
        assertEquals("Temporale", items[1].evaluation?.cause)
        assertNull(items.last().flagColor)
        assertNull(items.last().rainProb)
        assertNull(items[1].windDir)
        assertNull(items.last().windDir)
        assertNull(items.first().temperature)
    }

    @Test fun repeatedWallClockHoursHaveDistinctLabels() {
        val items = parseForecast(air, sea, now)
        assertEquals("02:00 +02:00", items[0].time)
        assertEquals("02:00 +01:00", items[1].time)
        assertEquals("03:00", items[2].time)
    }

    @Test fun missingMarineDataRetainsWindAndStormWithoutRating() {
        val items = parseForecast(air, null, now).map { it.ratedFor(profile) }
        assertTrue(items.isNotEmpty())
        assertTrue(items.all { it.flagColor == null && it.wave == null })
        assertTrue(items[1].isThunderstorm)
        val text = items[1].shareText(SailingUiState().selectedLocation, profile)
        assertTrue(text.contains("Temporale"))
        assertTrue(text.contains("non valutata"))
    }

    @Test fun noRatingWhenWeatherCodeIsMissing() {
        air.getJSONObject("hourly").remove("weather_code")
        val item = parseForecast(air, sea, now).first().ratedFor(profile)
        assertNull(item.flagColor)
    }

    @Test fun noPastDataWhenAllHoursExpired() {
        assertTrue(parseForecast(air, sea, now.plusSeconds(73 * 3600)).isEmpty())
    }

    @Test fun greenWindowsBreakAtGapsAndPreferEarliestTie() {
        val item = parseForecast(air, sea, now).first().ratedFor(profile)
        val day = listOf(0L, 1L, 3L, 4L, 5L, 6L).map { item.copy(start = item.start.plusHours(it)) }
        assertEquals(GreenWindow(day[2].start, 4), longestGreenWindow(day))
        val interrupted = day.toMutableList()
        interrupted[4] = day[4].copy(evaluation = null)
        assertEquals(GreenWindow(item.start, 2), longestGreenWindow(interrupted))
        assertNull(longestGreenWindow(listOf(item.copy(windSpeed = 5.0).ratedFor(profile))))
    }

    @Test fun noGreenWindowAcrossMidnight() {
        val item = parseForecast(air, sea, now).first().ratedFor(profile)
        val last = item.copy(start = item.start.withHour(23))
        val first = item.copy(start = last.start.plusHours(1))
        assertEquals(GreenWindow(last.start, 1), longestGreenWindow(listOf(last, first)))
    }
}
