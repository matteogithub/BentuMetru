package com.example.sailingapp

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.sailingapp.ui.theme.*
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.MarkerState
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.scale
import com.google.android.gms.maps.GoogleMapOptions

import androidx.compose.runtime.saveable.rememberSaveable

@Composable
fun LimitationsDialog(activeProfile: SailingProfile, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Info, contentDescription = null) },
        title = { Text(stringResource(R.string.model_info), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "Profilo attivo: ${activeProfile.label}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Text(
                    stringResource(R.string.method),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

@Composable
fun PrivacyDialog(onAccept: () -> Unit, onOpenPolicy: () -> Unit) {
    AlertDialog(onDismissRequest = { }, icon = { Icon(Icons.Default.Info, contentDescription = null) }, title = { Text(stringResource(R.string.privacy_title)) },
        text = { Text(stringResource(R.string.privacy_text), Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = onAccept) { Text(stringResource(R.string.acknowledge)) } },
        dismissButton = { TextButton(onClick = onOpenPolicy) { Text(stringResource(R.string.privacy_policy)) } }
    )
}

@Composable
internal fun BentuMetruMark(size: Dp) {
    Image(
        painter = painterResource(R.drawable.ic_sailing_app),
        contentDescription = null,
        modifier = Modifier.size(size).background(colorResource(R.color.ic_launcher_background), CircleShape)
    )
}

@Composable
fun InfoDialog(onDismiss: () -> Unit, onOpenPolicy: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { BentuMetruMark(56.dp) },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.version_build, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.credit_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 4.dp))
                Text(stringResource(R.string.credit_text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 12.dp))

                Text(stringResource(R.string.development_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 4.dp))
                Text(stringResource(R.string.development_text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 12.dp))

                Text(stringResource(R.string.privacy_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 4.dp))

                Text(stringResource(R.string.privacy_text), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onOpenPolicy) { Text(stringResource(R.string.privacy_policy)) }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                DataLinks()
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } }
    )
}

@Composable
fun WeatherMapOverview(
    latitude: Double,
    longitude: Double,
    windKnots: Double,
    windDegrees: Int?,
    flagColor: Color
) {
    val location = LatLng(latitude, longitude)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(location, 12f)
    }

    LaunchedEffect(location) {
        cameraPositionState.position = CameraPosition.fromLatLngZoom(location, 12f)
    }

    val intensityRatio = (windKnots / 30.0).toFloat().coerceIn(0f, 1f)

    val arrowAlpha = 0.4f + (intensityRatio * 0.6f)
    val arrowScale = 0.8f + (intensityRatio * 0.7f)

    GoogleMap(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(RoundedCornerShape(12.dp)),
        cameraPositionState = cameraPositionState,
        googleMapOptionsFactory = {
            GoogleMapOptions().liteMode(true)
        },
        uiSettings = MapUiSettings(
            zoomControlsEnabled = false,
            mapToolbarEnabled = false,
            scrollGesturesEnabled = false
        )
    ) {
        Circle(
            center = location,
            radius = 2500.0,
            fillColor = flagColor.copy(alpha = 0.35f),
            strokeColor = flagColor.copy(alpha = 0.8f),
            strokeWidth = 3f
        )

        if (windDegrees != null) MarkerComposable(
            windDegrees, windKnots,
            state = remember(location) { MarkerState(position = location) },
            anchor = Offset(0.5f, 0.5f)
        ) {
            Icon(
                imageVector = Icons.Default.Navigation,
                contentDescription = stringResource(R.string.wind_direction),
                tint = Color.Black.copy(alpha = arrowAlpha),
                modifier = Modifier
                    .size(36.dp)
                    .scale(arrowScale)
                    .rotate(windDegrees.toFloat() + 180f)
            )
        }
    }
}

@Composable
fun ProfileSelectionDialog(
    currentProfile: SailingProfile,
    currentBoat: Boat,
    onProfileSelected: (SailingProfile, Boat) -> Unit,
    onDismiss: () -> Unit
) {
    var type by rememberSaveable { mutableStateOf(currentBoat.type) }
    var length by rememberSaveable { mutableStateOf(currentBoat.waterline.display()) }
    val meters = length.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in 1.0..100.0 }
    var expanded by remember { mutableStateOf(false) }
    var selectedProfile by rememberSaveable { mutableStateOf(currentProfile) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.boat), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.profile_help),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                SailingProfile.entries.forEach { profile ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedProfile = profile }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        RadioButton(
                            selected = selectedProfile == profile,
                            onClick = { selectedProfile = profile }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                profile.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                profile.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                val t = selectedProfile.thresholds
                val yellow = (t.windMin + t.idealLow) / 2
                Text("Spinta con vento medio", fontWeight = FontWeight.Bold)
                Text(
                    "Arancione da ${t.windMin.display()} kn · Giallo da ${yellow.display()} kn · Verde da ${t.idealLow.display()} kn. " +
                        "Raffiche, mare e temporali possono ridurre la valutazione.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))
                Text(stringResource(R.string.boat_v2), fontWeight = FontWeight.Bold)
                Box {
                    TextButton(onClick = { expanded = true }) { Text("Tipo · ${type.label} ▾") }
                    DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                        BoatType.entries.forEach { option ->
                            DropdownMenuItem(text = { Text(option.label) }, onClick = {
                                type = option
                                length = option.suggestedLength.display()
                                expanded = false
                            })
                        }
                    }
                }
                OutlinedTextField(length, onValueChange = { length = it }, singleLine = true,
                    isError = meters == null,
                    label = { Text(stringResource(R.string.length)) },
                    supportingText = { Text(stringResource(R.string.length_hint)) })
            }
        },
        confirmButton = {
            Button(enabled = meters != null, onClick = {
                meters?.let { onProfileSelected(selectedProfile, Boat(type, it)) }
            }) { Text(stringResource(R.string.confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
@Composable
fun SaveFavoriteDialog(
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Star, contentDescription = null) },
        title = { Text(stringResource(R.string.save_favorite), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    stringResource(R.string.favorite_help),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name)) },
                    placeholder = { Text(stringResource(R.string.example_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name) }
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
