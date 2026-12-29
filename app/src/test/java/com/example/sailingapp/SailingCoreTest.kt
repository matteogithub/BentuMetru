package com.example.sailingapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SailingCoreTest {

    @Test
    fun `all profiles move continuously from calm through both intermediate colors`() {
        for (profile in SailingProfile.entries) {
            val t = profile.thresholds
            val mid = (t.windMin + t.idealLow) / 2
            val last = t.idealLow + (t.idealLow - t.windMin) / 2
            for ((wind, score) in listOf(0.0 to 0.0, t.windMin to 40.0, mid to 60.0,
                    t.idealLow to 80.0, last to 100.0, 30.0 to 100.0)) {
                assertEquals(score, thrustScore(wind, t), 1e-8)
            }
            for (step in 0..300) {
                val wind = step / 10.0
                val expected = when {
                    wind < t.windMin -> FlagColor.RED
                    wind < mid -> FlagColor.ORANGE
                    wind < t.idealLow -> FlagColor.YELLOW
                    else -> FlagColor.GREEN
                }
                assertEquals(expected, flagFor(thrustScore(wind, t)))
            }
        }
    }

    @Test
    fun `primary and comparison use identical boat and profile including after changes`() {
        val raw = ForecastItem(java.time.ZonedDateTime.now(), 9.0, 12.0, 0, 0.8, 2.0, 0, 20.0, 0,
            daylight = true, comparison = ComparisonWeather(9.0, 12.0, 0))
        val long = raw.ratedFor(SailingProfile.CROCIERA, Boat(waterline = 12.0))
        val short = long.ratedFor(SailingProfile.CROCIERA, Boat(waterline = 4.0))
        assertEquals(FlagColor.GREEN, long.flagColor)
        assertEquals(FlagColor.RED, short.flagColor)
        assertEquals(long.flagColor, long.comparisonFlag)
        assertEquals(short.flagColor, short.comparisonFlag)
        assertNull(longestGreenWindow(listOf(short)))
        val incomplete = short.copy(wave = null).ratedFor(SailingProfile.CROCIERA)
        assertNull(incomplete.flagColor)
        assertNull(incomplete.comparisonFlag)
    }

    @Test
    fun `a gust cannot turn light air green in either forecast`() {
        val row = ForecastItem(java.time.ZonedDateTime.now(), 4.0, 7.0, 0, 0.2, 4.0, null, null, 0,
            daylight = true, comparison = ComparisonWeather(5.0, 7.0, 0)).ratedFor(SailingProfile.CROCIERA)
        assertEquals(FlagColor.ORANGE, row.flagColor)
        assertEquals(FlagColor.YELLOW, row.comparisonFlag)
        assertNull(longestGreenWindow(listOf(row)))
        assertTrue(row.shareText(SailingUiState().selectedLocation, SailingProfile.CROCIERA).contains("Vento debole"))
    }

    @Test
    fun `rain is displayed independently and missing rain never blocks the flag`() {
        val row = ForecastItem(java.time.ZonedDateTime.now(), 10.0, 10.0, 0, 0.3, 6.0, 0, 20.0, 0)
        for (rain in listOf(0, 100, null)) {
            val result = row.copy(rainProb = rain).ratedFor(SailingProfile.CROCIERA)
            assertEquals(FlagColor.GREEN, result.flagColor)
            assertEquals(FlagColor.GREEN, result.evaluation?.flag)
        }
    }

    @Test
    fun `exact cutoffs are inclusive`() {
        for ((score, flag) in listOf(40.0 to FlagColor.ORANGE, 60.0 to FlagColor.YELLOW, 80.0 to FlagColor.GREEN)) {
            assertEquals(flag, flagFor(score))
            assertEquals(flag.ordinal - 1, flagFor(score - 0.0001).ordinal)
        }
    }

    @Test
    fun `fromLabel resolves a known label to its profile`() {
        assertEquals(SailingProfile.PRUDENTE, SailingProfile.fromLabel(SailingProfile.PRUDENTE.label))
        assertEquals(SailingProfile.SPORTIVO, SailingProfile.fromLabel(SailingProfile.SPORTIVO.label))
    }

    @Test
    fun `fromLabel falls back to CROCIERA for an unknown label`() {
        assertEquals(SailingProfile.CROCIERA, SailingProfile.fromLabel("does-not-exist"))
    }

    @Test
    fun `getWindDirection maps the eight cardinal points`() {
        assertEquals("N", getWindDirection(0))
        assertEquals("NE", getWindDirection(45))
        assertEquals("E", getWindDirection(90))
        assertEquals("SE", getWindDirection(135))
        assertEquals("S", getWindDirection(180))
        assertEquals("SO", getWindDirection(225))
        assertEquals("O", getWindDirection(270))
        assertEquals("NO", getWindDirection(315))
        assertEquals("N", getWindDirection(359))
    }

    @Test
    fun `isSameSpot matches coordinates within a small tolerance`() {
        val a = LocationItem("A", "", "", 39.21000, 9.11000)
        val bClose = LocationItem("B", "", "", 39.21005, 9.11005)
        val bFar = LocationItem("C", "", "", 39.30000, 9.20000)
        assertTrue(a.isSameSpot(bClose))
        assertTrue(!a.isSameSpot(bFar))
    }
}
