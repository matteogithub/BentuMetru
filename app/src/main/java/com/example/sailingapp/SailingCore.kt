package com.example.sailingapp

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class FlagColor(val description: String) {
    RED("Bassa"), ORANGE("Mediocre"), YELLOW("Discreta"), GREEN("Ottima")
}

private val dateFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)
private val hourFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ITALIAN)

fun ZonedDateTime.hourLabel(): String {
    val hour = format(hourFormat)
    // Durante il ritorno all'ora solare due ore locali hanno la stessa etichetta.
    return if (zone.rules.getValidOffsets(toLocalDateTime()).size > 1) "$hour $offset" else hour
}

data class ForecastItem(
    val start: ZonedDateTime,
    val windSpeed: Double,
    val windGust: Double?,
    val windDirDegrees: Int?,
    val wave: Double?,
    val wavePeriod: Double?,
    val rainProb: Int?,
    val temperature: Double?,
    val weatherCode: Int?,
    val daylight: Boolean? = null,
    val waveDirection: Int? = null,
    val windDistanceKm: Double? = null,
    val marineDistanceKm: Double? = null,
    val comparison: ComparisonWeather? = null,
    val evaluation: Evaluation? = null,
    val comparisonFlag: FlagColor? = null
) {
    val flagColor get() = evaluation?.flag
    val date get() = start.format(dateFormat).replaceFirstChar { it.uppercase() }
    val time get() = start.hourLabel()
    val windDir get() = windDirDegrees?.let(::getWindDirection)
    val isThunderstorm get() = weatherCode in THUNDERSTORM_CODES

    fun ratedFor(profile: SailingProfile, boat: Boat = Boat()): ForecastItem {
        if (wave == null || windGust == null || weatherCode == null) {
            return copy(evaluation = null, comparisonFlag = null)
        }
        val t = profile.thresholds
        val primary = evaluateV2(windSpeed, windGust, wave, wavePeriod, isThunderstorm, t, boat)
        val other = comparison?.let {
            evaluateV2(it.wind, it.gust, wave, wavePeriod, it.code in THUNDERSTORM_CODES, t, boat).flag
        }
        return copy(evaluation = primary, comparisonFlag = other)
    }
}

data class WindowFilter(
    val includeNight: Boolean = false,
    val startHour: Int = 0,
    val endHour: Int = 24,
    val minHours: Int = 1
) {
    init { require(startHour in 0..23 && endHour in (startHour + 1)..24 && minHours in 1..24) }
    fun accepts(item: ForecastItem) = item.flagColor == FlagColor.GREEN &&
        (includeNight || item.daylight == true) && item.start.hour in startHour until endHour
}

data class GreenWindow(val start: ZonedDateTime, val hours: Int) {
    val end get() = start.plusHours(hours.toLong())
}

// A parità di durata preferiamo la prima fascia. Un dato mancante interrompe la serie.
fun longestGreenWindow(day: List<ForecastItem>, filter: WindowFilter = WindowFilter()): GreenWindow? {
    var best: GreenWindow? = null
    var run: GreenWindow? = null
    for (item in day) {
        if (!filter.accepts(item)) {
            run = null
            continue
        }
        run = if (run != null && run.end == item.start && run.start.toLocalDate() == item.start.toLocalDate()) {
            run.copy(hours = run.hours + 1)
        } else GreenWindow(item.start, 1)
        if (best == null || run.hours > best.hours) best = run
    }
    return best?.takeIf { it.hours >= filter.minHours }
}

data class LocationItem(
    val name: String, val region: String, val country: String,
    val latitude: Double, val longitude: Double
) {
    val displayName: String get() =
        listOf(name, region, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
}

private const val LOCATION_MATCH_EPSILON = 0.0001

fun LocationItem.isSameSpot(other: LocationItem): Boolean =
    Math.abs(latitude - other.latitude) < LOCATION_MATCH_EPSILON &&
        Math.abs(longitude - other.longitude) < LOCATION_MATCH_EPSILON

data class SailingThresholds(
    val windMin: Double,
    val windVeto: Double,
    val gustVeto: Double,
    val waveMax: Double,
    val steepMax: Double,
    val idealLow: Double,
    val idealHigh: Double
)

enum class SailingProfile(
    val code: String,
    val label: String,
    val description: String,
    val thresholds: SailingThresholds
) {
    PRUDENTE(
        "prudente",
        "🟦 Prudente",
        "Per famiglie, neofiti o uscite rilassanti. Soglie molto cautelative.",
        SailingThresholds(4.0, 14.0, 16.0, 0.8, 0.06, 6.0, 12.0)
    ),
    CROCIERA(
        "crociera",
        "🟩 Crociera",
        "Per velisti medi e imbarcazioni da diporto. Soglie intermedie.",
        SailingThresholds(3.5, 18.0, 20.0, 1.5, 0.08, 6.0, 16.0)
    ),
    SPORTIVO(
        "sportivo",
        "🟥 Sportivo",
        "Per esperti e barche performanti. Soglie alte per vento forte e condizioni impegnative.",
        SailingThresholds(3.0, 22.0, 28.0, 2.0, 0.12, 5.0, 20.0)
    );

    companion object {
        fun fromLabel(label: String): SailingProfile {
            return entries.find { it.code == label || it.label == label } ?: CROCIERA
        }
    }
}

val THUNDERSTORM_CODES = setOf(95, 96, 99)
const val DEFAULT_COASTAL_PERIOD = 4.0

fun getWindDirection(degrees: Int): String {
    val directions = arrayOf("N", "NE", "E", "SE", "S", "SO", "O", "NO", "N")
    val index = Math.round((Math.floorMod(degrees, 360).toDouble()) / 45).toInt()
    return directions[index]
}

private val windNames = mapOf(
    "N" to "Tramontana", "NE" to "Grecale", "E" to "Levante", "SE" to "Scirocco",
    "S" to "Ostro", "SO" to "Libeccio", "O" to "Ponente", "NO" to "Maestrale"
)

val ForecastItem.windName get() = windNames[windDir]

fun angularDistance(a: Int, b: Int) = kotlin.math.abs(Math.floorMod(a - b + 180, 360) - 180)

fun ForecastItem.windOrigin(seaward: Int?): String? {
    if (seaward == null || windDirDegrees == null || windSpeed == 0.0) return null
    return when (angularDistance(windDirDegrees, seaward)) {
        in 0..67 -> "Dal mare"
        in 113..180 -> "Da terra"
        else -> "Parallelo alla costa"
    }
}
