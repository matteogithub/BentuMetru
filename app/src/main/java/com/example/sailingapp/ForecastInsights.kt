package com.example.sailingapp

import androidx.compose.foundation.Canvas
import com.example.sailingapp.ui.theme.DeepBlue
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import android.content.Intent
import android.widget.Toast
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.delay

@Composable
fun ForecastAge(updatedAt: Instant, item: ForecastItem, offline: Boolean) {
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(updatedAt) {
        while (true) {
            now = Instant.now()
            delay(60_000)
        }
    }
    val age = Duration.between(updatedAt, now).toMinutes().coerceAtLeast(0)
    val label = stringResource(R.string.age, age)
    Text((if (offline) "Copia locale · " else "") + label + " · ${item.start.zone.id}",
        style = MaterialTheme.typography.labelMedium,
        color = if (offline || age >= 180) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun WindowSummary(hours: List<ForecastItem>, includeNight: Boolean, onNight: (Boolean) -> Unit, select: (ForecastItem) -> Unit) {
    val window = remember(hours, includeNight) { longestGreenWindow(hours, WindowFilter(includeNight)) }
    val first = hours.first()
    val nightLabel = stringResource(R.string.night)
    val title = when (first.start.toLocalDate()) {
        java.time.LocalDate.now(first.start.zone) -> stringResource(R.string.today)
        java.time.LocalDate.now(first.start.zone).plusDays(1) -> stringResource(R.string.tomorrow)
        else -> first.date
    }
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            if (window != null) {
                val end = if (window.end.toLocalDate() != window.start.toLocalDate()) "24:00" else window.end.hourLabel()
                Text("Fascia verde ${window.start.hourLabel()} – $end", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold)
            } else {
                Text(stringResource(if (hours.all { it.flagColor == null }) R.string.data_missing else R.string.no_window),
                    style = MaterialTheme.typography.titleMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.night), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = includeNight, onCheckedChange = onNight,
                    modifier = Modifier.semantics { contentDescription = nightLabel })
                if (window != null) {
                    TextButton(onClick = { select(hours.first { it.start == window.start }) }) {
                        Text(stringResource(R.string.view_start))
                    }
                }
            }
        }
    }
}

@Composable
fun EvaluationPanel(item: ForecastItem, boat: Boat) {
    val v2 = item.evaluation ?: return
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("${boat.type.label} · ${boat.waterline.display()} m al galleggiamento",
            style = MaterialTheme.typography.bodySmall)
        for ((name, value) in listOf(stringResource(R.string.thrust) to v2.thrust, stringResource(R.string.control) to v2.control, stringResource(R.string.sea) to v2.sea)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(.42f), style = MaterialTheme.typography.labelMedium)
                LinearProgressIndicator(progress = { (value / 100).toFloat() }, modifier = Modifier.weight(.58f),
                    color = flagFor(value).tint, trackColor = Color.White.copy(alpha = .16f))
                Text("  ${floor(value).toInt()}/100", style = MaterialTheme.typography.labelMedium)
            }
        }
        val comparison = when (item.comparisonFlag) {
            null -> stringResource(R.string.no_icon)
            item.flagColor -> stringResource(R.string.agree_icon)
            else -> "ItaliaMeteo ICON-2I indica propulsione ${item.comparisonFlag.description.lowercase()}"
        }
        Text(comparison, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun LocalConditions(item: ForecastItem, spot: LocationItem) {
    var seaward by rememberSaveable(spot.latitude, spot.longitude) { mutableStateOf<Int?>(null) }
    var menu by remember { mutableStateOf(false) }
    val distances = listOfNotNull(
        item.windDistanceKm?.let { "vento %.1f km".format(Locale.ITALY, it) },
        item.marineDistanceKm?.let { "onde %.1f km".format(Locale.ITALY, it) }
    )
    if (distances.isNotEmpty()) Text("Distanza dalla cella · " + distances.joinToString(" · "),
        style = MaterialTheme.typography.bodySmall)
    val opposite = item.waveDirection != null && item.windDirDegrees != null &&
        item.windSpeed > 0 && (item.wave ?: 0.0) > 0 && angularDistance(item.waveDirection, item.windDirDegrees) >= 135
    item.waveDirection?.let {
        Text("Onda da ${getWindDirection(it)} · $it°" + if (opposite) stringResource(R.string.opposite) else "",
            style = MaterialTheme.typography.bodySmall)
    }
    Box {
        TextButton(onClick = { menu = true }) {
            Text(seaward?.let { "Mare verso ${getWindDirection(it)} · ${item.windOrigin(it) ?: "—"}" }
                ?: stringResource(R.string.offshore_select))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            for (d in 0..315 step 45) {
                DropdownMenuItem(text = { Text("Mare verso ${getWindDirection(d)}") }, onClick = { seaward = d; menu = false })
            }
            DropdownMenuItem(text = { Text(stringResource(R.string.reset)) }, onClick = { seaward = null; menu = false })
        }
    }
}

@Composable
fun DataLinks() {
    val context = LocalContext.current
    fun open(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(context, "Nessun browser disponibile", Toast.LENGTH_SHORT).show()
        }
    }
    Column {
        TextButton(onClick = { open("https://www.meteoam.it/it/previsioni-testuali") }) {
            Text(stringResource(R.string.official))
        }
        TextButton(onClick = { open("https://www-static.meteoam.it/maps/index.html?map=meteomar") }) {
            Text("Meteomar · Aeronautica Militare")
        }
        TextButton(onClick = { open("https://open-meteo.com/") }) {
            Text(stringResource(R.string.attribution))
        }
    }
}

@Composable
fun HourlyChart(rows: List<ForecastItem>) {
    val maxWind = (ceil(rows.maxOf { maxOf(it.windGust ?: 0.0, it.windSpeed) } / 5) * 5).coerceAtLeast(5.0)
    val maxWave = ceil(rows.maxOf { it.wave ?: 0.0 }).coerceAtLeast(1.0)
    val wind = MaterialTheme.colorScheme.primary
    val gust = MaterialTheme.colorScheme.onSurface
    val wave = if (androidx.compose.foundation.isSystemInDarkTheme()) Color(0xFFA5BAFF) else Color(0xFF354DAD)
    val caption = "Vento e raffiche 0–${maxWind.toInt()} kn · Onda 0–${maxWave.toInt()} m"
    Surface(shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(caption, style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.chart_wind), color = wind)
                Text(stringResource(R.string.chart_gust), color = gust)
                Text(stringResource(R.string.chart_wave), color = wave)
            }
            val counts = remember(rows) { rows.groupingBy { it.flagColor }.eachCount() }
            Text("Propulsione · tutte le ore mostrate", Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.labelMedium)
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (flag in FlagColor.entries) {
                    Surface(color = flag.tint, contentColor = DeepBlue, shape = MaterialTheme.shapes.small) {
                        Text("${flag.description} · ${counts[flag] ?: 0} h",
                            Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
                counts[null]?.let { Text("Senza valutazione · $it h", style = MaterialTheme.typography.labelMedium) }
            }
            val slots = Duration.between(rows.first().start, rows.last().start).toHours().toInt() + 1
            Column(Modifier.horizontalScroll(rememberScrollState()).width((slots * 38).dp)) {
                Canvas(Modifier.fillMaxWidth().height(100.dp).semantics { contentDescription = caption }) {
                    val dx = size.width / slots
                    fun index(row: ForecastItem) = Duration.between(rows.first().start, row.start).toHours()
                    for (row in rows) {
                        drawRect(row.flagColor.tint.copy(alpha = .28f), Offset(dx * index(row), 0f), Size(dx, size.height))
                    }
                    fun line(color: Color, max: Double, dashed: Boolean = false, value: (ForecastItem) -> Double?) {
                        var prev: Offset? = null
                        rows.forEachIndexed { i, row ->
                            val point = value(row)?.let {
                                Offset(dx * (index(row) + .5f), size.height * (.95f - .9f * (it / max).toFloat()))
                            }
                            if (point != null) {
                                if (prev != null && rows[i - 1].start.plusHours(1) == row.start) {
                                    drawLine(color, prev!!, point, 2.dp.toPx(), pathEffect = if (dashed)
                                        androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(9f, 6f)) else null)
                                }
                                drawCircle(color, 2.5.dp.toPx(), point)
                            }
                            prev = point
                        }
                    }
                    line(wind, maxWind) { it.windSpeed }
                    line(gust, maxWind, true) { it.windGust }
                    line(wave, maxWave) { it.wave }
                }
                Row {
                    repeat(slots) {
                        Text("%02d".format(rows.first().start.plusHours(it.toLong()).hour), Modifier.width(38.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
