package com.example.sailingapp

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sailingapp.ui.theme.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFormat = DateTimeFormatter.ofPattern("EEE d", Locale.ITALIAN)
internal fun Double.display() = toString().removeSuffix(".0").replace('.', ',')
private val ForecastItem.waveLabel get() = wave?.let { "${it.display()} m" } ?: "—"
private val ForecastItem.rainLabel get() = rainProb?.let { "$it%" } ?: "—"
private val ForecastItem.tempLabel get() = temperature?.let { "${it.display()} °C" } ?: "—"
private val ForecastItem.periodLabel get() = when {
    wave == null -> "—"
    wavePeriod == null -> "4 s stim."
    else -> "${wavePeriod.display()} s"
}
private val ForecastItem.note get() = listOfNotNull(
    evaluation?.cause,
    if (isThunderstorm && evaluation == null) "Temporale" else null,
    when {
        wave == null -> "Dati mare assenti"
        flagColor == null -> "Dati meteo incompleti"
        else -> null
    }
).joinToString(" · ")

internal val FlagColor?.tint get() = when (this) {
    FlagColor.GREEN -> FlagGreen
    FlagColor.YELLOW -> FlagYellow
    FlagColor.ORANGE -> FlagOrange
    FlagColor.RED -> FlagRed
    null -> Unrated
}

internal fun ForecastItem.shareText(location: LocationItem, profile: SailingProfile): String = buildString {
    appendLine("BentuMetru · ${location.displayName}")
    appendLine("$date, ore $time (${start.zone.id})")
    appendLine("Vento ${windSpeed.display()} kn${windDir?.let { " da $it" }.orEmpty()} · raffiche ${windGust?.display() ?: "—"} kn")
    appendLine("Onda $waveLabel · periodo $periodLabel")
    appendLine("Temperatura $tempLabel · pioggia $rainLabel")
    appendLine("Propulsione ${flagColor?.description?.lowercase() ?: "non valutata"} · ${profile.label}")
    if (note.isNotBlank()) appendLine(note)
    append("Dati elaborati da https://open-meteo.com/ (CC BY 4.0). Non valuta la sicurezza. Consulta i bollettini ufficiali.")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForecastDashboard(state: SailingUiState, onRefresh: () -> Unit, onLimits: () -> Unit, onNight: (Boolean) -> Unit = {}) {
    val forecasts = state.forecastList
    val days = remember(forecasts) { forecasts.groupBy { it.start.toLocalDate() } }
    val scope = rememberCoroutineScope()
    val list = key(state.selectedLocation) { rememberLazyListState() }
    var details by rememberSaveable(state.selectedLocation) { mutableStateOf(false) }
    val spot = state.selectedLocation
    var selection by rememberSaveable(spot.latitude, spot.longitude) { mutableStateOf<Long?>(null) }
    var mapVisible by rememberSaveable { mutableStateOf(false) }
    val active = forecasts.firstOrNull { it.start.toEpochSecond() == selection } ?: forecasts.firstOrNull()
    val select: (ForecastItem) -> Unit = {
        selection = it.start.toEpochSecond()
        details = true
    }
    if (details && active != null) {
        Dialog(onDismissRequest = { details = false }) {
            Surface(shape = MaterialTheme.shapes.large) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    WindSummary(active, state.activeProfile, state.boat, spot, mapVisible) { mapVisible = !mapVisible }
                    state.updatedAt?.let { ForecastAge(it, active, state.offline) }
                    TextButton(onClick = { details = false }) { Text(stringResource(R.string.close)) }
                }
            }
        }
    }
    PullToRefreshBox(isRefreshing = state.isLoading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.errorMessage?.let { message ->
                item {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = onRefresh) { Text(stringResource(R.string.refresh)) }
                        }
                    }
                }
            }
            if (active == null) return@LazyColumn
            val date = active.start.toLocalDate()
            val hours = days.getValue(date)
            item {
                WindowSummary(hours, state.includeNight, onNight, select)
                state.updatedAt?.let { ForecastAge(it, active, state.offline) }
            }
            stickyHeader {
                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
                    .padding(vertical = 6.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.forEach { (day, rows) ->
                        val selected = day == date
                        val label = day.format(dayFormat).replace(".", "").replaceFirstChar { it.uppercase() }
                        Surface(selected = selected, onClick = {
                            selection = rows.first().start.toEpochSecond()
                            scope.launch { list.scrollToItem(0) }
                        },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) DeepBlue else MaterialTheme.colorScheme.surface,
                            contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                            border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Column(Modifier.widthIn(min = 77.dp).padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                val summary = rows.groupingBy { it.flagColor }.eachCount().entries.joinToString { (flag, n) ->
                                    "$n ore ${flag?.description ?: "senza valutazione"}"
                                }
                                Canvas(Modifier.size(64.dp, 16.dp).semantics { contentDescription = summary }) {
                                    val step = size.width / rows.size
                                    rows.forEachIndexed { index, row ->
                                        val h = size.height * ((row.flagColor?.ordinal ?: -1) + 2) / 5f
                                        drawRect(row.flagColor.tint, Offset(step * index, size.height - h),
                                            Size(step * .9f, h))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                WindSummary(active, state.activeProfile, state.boat, spot, mapVisible) { mapVisible = !mapVisible }
                LocalConditions(active, spot)
                Text(stringResource(R.string.model_limit),
                    Modifier.fillMaxWidth().clickable(onClick = onLimits).padding(vertical = 6.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DataLinks()
            }
            item { HourlyChart(hours) }
            item {
                Text(stringResource(R.string.forecast_title), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold)
            }
            items(hours, key = { it.start.toEpochSecond() }) { item ->
                HourRow(item, active == item) { select(item) }
            }
        }
    }
}

@Composable
private fun WindSummary(item: ForecastItem, profile: SailingProfile, boat: Boat, location: LocationItem,
                        mapVisible: Boolean, toggleMap: () -> Unit) {
    val context = LocalContext.current
    Surface(color = DeepBlue, contentColor = Color.White, shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(DeepBlue, Ocean))).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${item.date} · ${item.time}", Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (BuildConfig.HAS_MAPS_KEY) {
                    IconButton(onClick = toggleMap) {
                        Icon(Icons.Default.Map, if (mapVisible) stringResource(R.string.hide_map) else stringResource(R.string.show_map))
                    }
                }
                IconButton(onClick = {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, item.shareText(location, profile))
                    }
                    context.startActivity(Intent.createChooser(share, "Condividi previsione"))
                }) { Icon(Icons.Default.Share, "Condividi previsione") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.wind), color = Mist, style = MaterialTheme.typography.labelMedium, letterSpacing = 1.5.sp)
                    Text("${item.windSpeed.display()} kn", fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold)
                    Text("Raffiche ${item.windGust?.display() ?: "—"} kn", style = MaterialTheme.typography.bodyMedium, color = Mist)
                }
                WindCompass(item)
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = Mist.copy(alpha = 0.3f))
            BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                val metrics = listOf(stringResource(R.string.waves) to item.waveLabel, stringResource(R.string.period) to item.periodLabel,
                    stringResource(R.string.air) to item.tempLabel, stringResource(R.string.rain) to item.rainLabel)
                val columns = if (maxWidth < 288.dp * LocalDensity.current.fontScale) 2 else 4
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    metrics.chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { (name, value) ->
                                Column(Modifier.weight(1f)) {
                                    Text(name, style = MaterialTheme.typography.labelMedium, color = Mist)
                                    Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            Surface(color = item.flagColor.tint, contentColor = DeepBlue, shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp)) {
                    Text("Propulsione ${item.flagColor?.description?.lowercase() ?: "non valutata"}",
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (item.note.isNotBlank()) Text(item.note, style = MaterialTheme.typography.bodySmall)
                }
            }
            EvaluationPanel(item, boat)
            if (BuildConfig.HAS_MAPS_KEY && mapVisible) {
                Spacer(Modifier.height(12.dp))
                WeatherMapOverview(location.latitude, location.longitude, item.windSpeed, item.windDirDegrees, item.flagColor.tint)
            }
        }
    }
}

@Composable
private fun WindCompass(item: ForecastItem) {
    val degrees = item.windDirDegrees
    val label = if (degrees != null) "Da ${item.windDir} · $degrees°" else "Direzione assente"
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Box(Modifier.size(94.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2
                drawCircle(Mist.copy(alpha = .25f), radius * .78f, style = Stroke(1.dp.toPx()))
                repeat(36) { tick ->
                    rotate(tick * 10f) {
                        val major = tick % 9 == 0
                        drawLine(if (major) Foam else Mist.copy(alpha = .6f),
                            Offset(center.x, 0f), Offset(center.x, radius * if (major) .18f else .09f),
                            if (major) 2.dp.toPx() else 1.dp.toPx())
                    }
                }
            }
            if (degrees != null) {
                Icon(Icons.Default.Navigation, stringResource(R.string.direction), Modifier.size(44.dp).rotate(degrees + 180f), tint = Foam)
            }
            Text("N", Modifier.align(Alignment.TopCenter).padding(top = 8.dp), color = Mist, fontSize = 10.sp, lineHeight = 12.sp)
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = Foam)
        item.windName?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Mist) }
    }
}

@Composable
private fun HourRow(item: ForecastItem, selected: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.medium,
        border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.time, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    Surface(color = item.flagColor.tint, contentColor = DeepBlue, shape = RoundedCornerShape(8.dp)) {
                        Text(item.flagColor?.description ?: "Non valutata", Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.width(6.dp))
                Text(item.tempLabel, style = MaterialTheme.typography.bodySmall)
                Icon(Icons.Default.ChevronRight, stringResource(R.string.details))
            }
            Spacer(Modifier.height(6.dp))
            Text("Vento ${item.windSpeed.display()} kn ${item.windDir.orEmpty()} · raffiche ${item.windGust?.display() ?: "—"} kn",
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text("Onda ${item.waveLabel} · ${item.periodLabel}   /   Pioggia ${item.rainLabel}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (item.note.isNotBlank()) {
                Text(item.note, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium,
                    color = if (item.flagColor == FlagColor.RED || item.isThunderstorm) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Preview(name = "Costa", widthDp = 390, heightDp = 800)
@Preview(name = "Compatto", widthDp = 320, heightDp = 640, fontScale = 1.15f)
@Composable
private fun DashboardPreview() {
    val start = ZonedDateTime.parse("2026-07-14T11:00:00+02:00[Europe/Rome]")
    val hours = List(72) { i ->
        ForecastItem(start.plusHours(i.toLong()), 12.5, 15.0 + i % 8, 315, 0.4, 5.2, 10, 26.0, 1)
            .ratedFor(SailingProfile.CROCIERA)
    }
    BentuMetruTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            ForecastDashboard(SailingUiState(forecastList = hours, updatedAt = start.toInstant()), {}, {})
        }
    }
}
