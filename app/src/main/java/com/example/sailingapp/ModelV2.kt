package com.example.sailingapp

import kotlin.math.PI
import kotlin.math.pow

enum class BoatType(val code: String, val label: String, val suggestedLength: Double) {
    DINGHY("dinghy", "Deriva", 4.0),
    KEELBOAT("keel", "Cabinato", 9.0),
    MULTIHULL("multi", "Multiscafo", 11.0)
}

data class Boat(val type: BoatType = BoatType.KEELBOAT, val waterline: Double = 9.0) {
    init { require(waterline in 1.0..100.0) }
}

data class ComparisonWeather(val wind: Double, val gust: Double, val code: Int)

data class Evaluation(
    val thrust: Double,
    val control: Double,
    val sea: Double,
    val cause: String?,
    val flag: FlagColor
)

internal fun flagFor(score: Double) = when {
    score >= 80 -> FlagColor.GREEN
    score >= 60 -> FlagColor.YELLOW
    score >= 40 -> FlagColor.ORANGE
    else -> FlagColor.RED
}

fun filteredAcceleration(height: Double, period: Double, length: Double): Double =
    minOf(PI * PI * height / (period * period), 9.81 * height / (2 * length))

// Il minimo di profilo apre l’arancione. Il verde inizia solo alla soglia ideale.
// Il tratto centrale prosegue con la stessa pendenza fino a 100.
internal fun thrustScore(wind: Double, t: SailingThresholds): Double =
    if (wind < t.windMin) 40 * wind.coerceAtLeast(0.0) / t.windMin
    else (40 + 40 * (wind - t.windMin) / (t.idealLow - t.windMin)).coerceAtMost(100.0)

fun evaluateV2(
    wind: Double, gust: Double, height: Double, period: Double?,
    storm: Boolean, t: SailingThresholds, boat: Boat
): Evaluation {
    val thrust = thrustScore(wind, t)
    val ratio = gust / wind.coerceAtLeast(0.1)
    val gustControl = 100 - 70 * ((gust - t.idealHigh) / (t.gustVeto - t.idealHigh)).coerceIn(0.0, 1.0)
    val variability = 100 - 30 * (ratio - 1.5).coerceAtLeast(0.0)
    val control = if (wind > t.windVeto || gust > t.gustVeto) 0.0
        else minOf(gustControl, variability.coerceAtLeast(0.0))

    val a = filteredAcceleration(height, period?.takeIf { it > 0 } ?: DEFAULT_COASTAL_PERIOD, boat.waterline)
    val motion = (100 - 100 * (a - 0.315).coerceAtLeast(0.0) / (PI * PI * t.steepMax)).coerceAtLeast(0.0)
    val size = 100 - 50 * (height / t.waveMax).pow(2)
    val sea = if (height > t.waveMax) 0.0 else minOf(motion, size)
    val score = minOf(thrust, control, sea)
    val cause = when {
        storm -> "Temporale"
        wind > t.windVeto -> "Vento oltre soglia"
        gust > t.gustVeto -> "Raffiche oltre soglia"
        height > t.waveMax -> "Onde oltre soglia"
        score >= 80 -> null
        score == sea -> "Mare formato"
        wind < t.windMin -> "Bonaccia"
        score == control -> "Raffiche"
        else -> "Vento debole"
    }
    return Evaluation(thrust, control, sea, cause, if (storm) FlagColor.RED else flagFor(score))
}
