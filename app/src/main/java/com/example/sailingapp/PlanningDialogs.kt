package com.example.sailingapp

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*
import java.util.Locale

@Composable
fun PointPicker(origin: LocationItem, onPoint: (LocationItem) -> Unit, close: () -> Unit) {
    var point by rememberSaveable { mutableStateOf(LatLng(origin.latitude, origin.longitude)) }
    val camera = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(point, 11f) }
    Dialog(onDismissRequest = close) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(14.dp)) {
                Text(stringResource(R.string.map_help), style = MaterialTheme.typography.titleMedium)
                GoogleMap(modifier = Modifier.fillMaxWidth().weight(1f), cameraPositionState = camera,
                    onMapClick = { point = it }) {
                    Marker(state = remember(point) { MarkerState(point) })
                }
                val coords = String.format(Locale.US, "%.4f°, %.4f°", point.latitude, point.longitude)
                Text(coords)
                Row {
                    TextButton(onClick = close) { Text(stringResource(R.string.cancel)) }
                    Button(onClick = { onPoint(LocationItem(coords, "", "", point.latitude, point.longitude)) }) {
                        Text(stringResource(R.string.use_point))
                    }
                }
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, bounds: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        TextButton(onClick = { onChange(value - 1) }, enabled = value > bounds.first) { Text("−") }
        Text(value.toString())
        TextButton(onClick = { onChange(value + 1) }, enabled = value < bounds.last) { Text("+") }
    }
}

@Composable
fun PlanningDialog(state: SailingUiState, model: SailingViewModel, close: () -> Unit) {
    var from by rememberSaveable { mutableIntStateOf(9) }
    var to by rememberSaveable { mutableIntStateOf(18) }
    var duration by rememberSaveable { mutableIntStateOf(3) }
    val dismiss = { model.clearComparison(); close() }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.compare)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (state.favorites.isEmpty()) {
                    Text(stringResource(R.string.no_favorites))
                } else {
                    Text("Orari locali · ${state.activeProfile.label}")
                    Stepper(stringResource(R.string.from_hour), from, 0 until to) { from = it; model.clearComparison() }
                    Stepper(stringResource(R.string.to_hour), to, from + 1..24) { to = it; model.clearComparison() }
                    Stepper(stringResource(R.string.duration), duration, 1..24) { duration = it; model.clearComparison() }
                    Text(if (state.includeNight) stringResource(R.string.night_on) else stringResource(R.string.daylight_only))
                    Button(enabled = !state.comparing && duration <= to - from, onClick = {
                        model.compareFavorites(WindowFilter(state.includeNight, from, to, duration))
                    }) { Text(stringResource(R.string.search_favorites)) }
                    if (duration > to - from) Text(stringResource(R.string.time_filter_error))
                    if (state.comparing) LinearProgressIndicator(Modifier.fillMaxWidth())
                    for (match in state.matches) {
                        val w = match.window
                        val label = when {
                            match.unavailable -> stringResource(R.string.insufficient)
                            w == null -> stringResource(R.string.no_match)
                            else -> "${w.start.dayOfMonth}/${w.start.monthValue} · ${w.start.hourLabel()}–${w.end.hourLabel()} (${w.hours} h)"
                        }
                        HorizontalDivider()
                        TextButton(onClick = { model.selectLocation(match.location); dismiss() }) {
                            Text("${match.location.name}\n$label")
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.close)) } }
    )
}

@Composable
fun AlertSettings(close: () -> Unit) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(alertsEnabled(context)) }
    var denied by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        denied = !allowed
        enabled = allowed
        enableAlerts(context, allowed)
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.alerts)) },
        text = {
            Column {
                Text(stringResource(R.string.alerts_hint))
                Switch(checked = enabled, onCheckedChange = {
                    if (it && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else { enabled = it; enableAlerts(context, it) }
                })
                if (denied) Text(stringResource(R.string.alert_denied))
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.close)) } }
    )
}
