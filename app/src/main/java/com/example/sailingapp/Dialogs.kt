package com.example.sailingapp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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
        title = { Text("Dati e Limiti del Modello", fontWeight = FontWeight.Bold) },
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
                    "Previsioni elaborate da Open-Meteo con combinazione automatica multi-modello.\n" +
                            "L'algoritmo calcola la qualità della propulsione a vela, NON valuta la sicurezza globale. " +
                            "Non tiene conto di: imbarcazione, esperienza equipaggio e tipologia uscita.\n\nSe manca il periodo dell’onda, il calcolo usa 4 s. Senza altezza dell’onda, probabilità di pioggia o codice meteo la valutazione resta assente. Le fasce verdi raggruppano le ore consecutive con propulsione ottima.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Chiudi") }
        }
    )
}

@Composable
fun PrivacyDialog(onAccept: () -> Unit, onOpenPolicy: () -> Unit) {
    AlertDialog(onDismissRequest = { }, icon = { Icon(Icons.Default.Info, contentDescription = null) }, title = { Text("Privacy e posizione") },
        text = { Text(PRIVACY_TEXT, Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = onAccept) { Text("Ho capito") } },
        dismissButton = { TextButton(onClick = onOpenPolicy) { Text("Privacy Policy") } }
    )
}

@Composable
fun InfoDialog(onDismiss: () -> Unit, onOpenPolicy: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Info, contentDescription = null) },
        title = { Text("BentuMetru", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text("Ideazione e Modello", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 4.dp))
                Text("Architettura logica, design e formule matematiche per l'idoneità alla vela ideati e sviluppati da Matteo Fraschini.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 12.dp))

                Text("Sviluppo Tecnico", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 4.dp))
                Text("Implementazione Jetpack Compose in Kotlin realizzata con il supporto dell'IA (Gemini), sotto revisione e validazione dell'autore.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 12.dp))

                Text("Privacy e Posizione", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 4.dp))

                Text(PRIVACY_TEXT, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onOpenPolicy) { Text("Informativa sulla privacy") }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text("Dati forniti in tempo reale tramite API Open-Meteo.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Chiudi") } }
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
                contentDescription = "Direzione Vento",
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
    onProfileSelected: (SailingProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedProfile by rememberSaveable { mutableStateOf(currentProfile) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Profilo", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Scegli il profilo che meglio si adatta alla tua esperienza e al tipo di uscita:",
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

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "⚠️ Modificando il profilo, le valutazioni saranno tarate sulla tua esperienza. La responsabilità della scelta e della navigazione resta al Comandante.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        confirmButton = {
            Button(onClick = { onProfileSelected(selectedProfile) }) {
                Text("Conferma")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annulla")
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
        title = { Text("Salva nei preferiti", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "Scegli il nome con cui salvare questo punto:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome") },
                    placeholder = { Text("Es. Il mio ormeggio, Boa sud...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name) }
            ) { Text("Salva") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annulla") }
        }
    )
}
