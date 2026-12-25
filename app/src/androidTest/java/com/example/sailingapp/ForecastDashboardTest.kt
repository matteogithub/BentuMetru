package com.example.sailingapp

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.sailingapp.ui.theme.BentuMetruTheme
import org.junit.Rule
import org.junit.Test
import java.time.ZonedDateTime

class ForecastDashboardTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun selectingDayAndHourUpdatesSummary() {
        val start = ZonedDateTime.parse("2026-07-14T11:00:00+02:00[Europe/Rome]")
        val hours = List(72) { i ->
            ForecastItem(start.plusHours(i.toLong()), 12.5, 15.0, 315, 0.4, 5.2, 10, 26.0, 1)
                .ratedFor(SailingProfile.CROCIERA)
        }
        compose.setContent {
            BentuMetruTheme(darkTheme = false) {
                ForecastDashboard(SailingUiState(forecastList = hours, updatedAt = start.toInstant()), {}, {})
            }
        }
        compose.onNodeWithText("Propulsione ottima").assertIsDisplayed()
        compose.onNodeWithText("Mer 15").performClick()
        compose.onNodeWithText("Mercoledì 15 luglio · 00:00").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("01:00"))
        compose.onNodeWithText("01:00").performClick()
        compose.onNodeWithText("Mercoledì 15 luglio · 01:00").assertIsDisplayed()
    }
}
