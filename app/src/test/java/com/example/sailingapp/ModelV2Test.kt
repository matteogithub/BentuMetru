package com.example.sailingapp

import org.junit.Assert.*
import org.junit.Test
import java.time.ZonedDateTime

class ModelV2Test {
    private val t = SailingProfile.CROCIERA.thresholds
    private fun rate(w: Double, g: Double, h: Double = 0.0, p: Double = 4.0, profile: SailingThresholds = t) =
        evaluateV2(w, g, h, p, false, profile, Boat())

    @Test fun fiveDemonstrationCases() {
        assertEquals(FlagColor.ORANGE, rate(4.0, 7.0).flag)
        assertEquals("Vento debole", rate(4.0, 7.0).cause)
        assertEquals(FlagColor.ORANGE, rate(5.0, 15.0).flag)
        assertEquals("Raffiche", rate(5.0, 15.0).cause)
        assertEquals(FlagColor.YELLOW, rate(14.0, 18.2).flag)
        assertEquals("Raffiche", rate(14.0, 18.2).cause)
        assertEquals(FlagColor.GREEN, rate(10.0, 12.0, 0.2, 1.8).flag)
        assertEquals(FlagColor.ORANGE, rate(12.0, 14.0, 1.5, 9.0).flag)
        assertEquals("Mare formato", rate(12.0, 14.0, 1.5, 9.0).cause)
    }

    @Test fun monotonicAcrossProfilesWindGustAndSea() {
        for (wind in 1..25) for (gust in wind..32) for (wave in 0..22) {
            var previous = 0
            for (p in SailingProfile.entries) {
                val w = wind.toDouble()
                val g = gust.toDouble()
                val h = wave / 10.0
                val result = rate(w,g,h,3.8,p.thresholds)
                assertTrue(result.control >= rate(w,g + 0.1,h,3.8,p.thresholds).control)
                assertTrue(result.sea >= rate(w,g,h + 0.01,3.8,p.thresholds).sea)
                assertTrue(result.flag.ordinal >= previous)
                previous = result.flag.ordinal
            }
        }
    }

    @Test fun vetoBoundariesAndStableProfileCodes() {
        for (p in SailingProfile.entries) {
            val s = p.thresholds
            assertEquals(p, SailingProfile.fromLabel(p.label))
            assertEquals(p, SailingProfile.fromLabel(p.code))
            assertEquals("Bonaccia", rate(s.windMin - 0.01, 4.0, profile = s).cause)
            assertEquals("Vento debole", rate(s.windMin, 4.0, profile = s).cause)
            assertTrue(rate(s.windVeto, s.windVeto, profile = s).control > 0)
            assertEquals("Vento oltre soglia", rate(s.windVeto + 0.01, s.windVeto, profile = s).cause)
            assertTrue(rate(10.0, s.gustVeto, profile = s).control > 0)
            assertEquals("Raffiche oltre soglia", rate(1.0, s.gustVeto + 0.01, profile = s).cause)
            assertTrue(rate(10.0, 12.0, s.waveMax, 9.0, s).sea > 0)
            assertEquals("Onde oltre soglia", rate(1.0, 2.0, s.waveMax + 0.01, 9.0, s).cause)
            val storm = evaluateV2(1.0, 30.0, 3.0, 4.0, true, s, Boat())
            assertEquals("Temporale", storm.cause)
            assertEquals(FlagColor.RED, storm.flag)
            assertEquals(FlagColor.RED, evaluateV2(10.0,12.0,0.0,4.0,true,s,Boat()).flag)
        }
    }

    @Test fun missingOrInvalidPeriodUsesDefault() {
        for (p in listOf(null, 0.0, -5.0)) {
            assertEquals(rate(10.0, 12.0, 1.0), evaluateV2(10.0, 12.0, 1.0, p, false, t, Boat()))
        }
    }

    @Test fun filterAndOfflineRoundTrip() {
        val start = ZonedDateTime.parse("2026-07-14T07:00:00+02:00[Europe/Rome]")
        val rows = List(6) { i ->
            ForecastItem(start.plusHours(i.toLong()), 10.0, 12.0, 315, .2, 4.0, null, null, 0,
                daylight = i > 0, comparison = ComparisonWeather(12.0,24.0,0))
        }
        val cache = Snapshot(SailingUiState().selectedLocation, start.toInstant(), rows)
        assertEquals(cache, Snapshot.decode(cache.encode()))
        assertNull(Snapshot.decode("{"))
        assertEquals(5, cache.remaining(start.toInstant().plusSeconds(3600)).size)
        val day = rows.map { it.ratedFor(SailingProfile.CROCIERA) }
        assertEquals(FlagColor.RED, day.first().comparisonFlag)
        assertEquals(5, longestGreenWindow(day)?.hours)
        assertEquals(6, longestGreenWindow(day, WindowFilter(true))?.hours)
        assertEquals(3, longestGreenWindow(day, WindowFilter(false,9,12,3))?.hours)
        assertNull(longestGreenWindow(day, WindowFilter(false,9,12,4)))
        assertEquals("Maestrale", day.first().windName)
        assertEquals(20, angularDistance(350,10))
        assertEquals(111.195, distanceKm(0.0,0.0,0.0,1.0),0.01)
    }
}
