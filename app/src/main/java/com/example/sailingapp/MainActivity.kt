package com.example.sailingapp

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.Instant
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.sailingapp.ui.theme.BentuMetruTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.dataStore by preferencesDataStore(name = "settings")
private val PRIVACY_ACCEPTED_KEY = booleanPreferencesKey("privacy_forecast_cache")
internal const val PRIVACY_POLICY_URL = "https://github.com/matteogithub/BentuMetru/blob/main/PRIVACY_POLICY.md"

class MainActivity : ComponentActivity() {
    private val model by viewModels<SailingViewModel> {
        viewModelFactory {
            initializer { SailingViewModel(SailingRepository(application), AppPreferences(application)) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BentuMetruTheme { BentuMetruScreen(model) }
        }
    }
}

private enum class Panel { MAP, PLAN, ALERTS, SEARCH, PROFILE, FAVORITE, LIMITS, INFO, PRIVACY }

@Composable
fun BentuMetruScreen(viewModel: SailingViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = remember { SnackbarHostState() }
    val export = rememberExport(state, messages)
    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    var menu by remember { mutableStateOf(false) }
    val close = { panel = null }
    val openPolicy = {
        val intent = Intent(Intent.ACTION_VIEW, PRIVACY_POLICY_URL.toUri())
        try {
            context.startActivity(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            scope.launch { messages.showSnackbar("Nessun browser disponibile.") }
        }
        Unit
    }

    LaunchedEffect(Unit) {
        if (context.dataStore.data.first()[PRIVACY_ACCEPTED_KEY] != true) panel = Panel.PRIVACY
    }

    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, viewModel) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = Instant.now()
                viewModel.onClockChanged(now)
                delay((3600L - now.epochSecond % 3600L) * 1000L)
            }
        }
    }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) viewModel.fetchGpsLocation()
        else scope.launch { messages.showSnackbar("Permesso negato. Puoi cercare la località per nome.") }
    }

    when (panel) {
        Panel.MAP -> PointPicker(state.selectedLocation, { viewModel.selectLocation(it); close() }, close)
        Panel.PLAN -> PlanningDialog(state, viewModel, close)
        Panel.ALERTS -> AlertSettings(close)
        Panel.SEARCH -> LocationDialog(
            state, viewModel::onSearchQueryChanged,
            onSelect = { viewModel.selectLocation(it); close() },
            onMap = { viewModel.onSearchQueryChanged(""); panel = Panel.MAP },
            onGps = {
                close()
                viewModel.onSearchQueryChanged("")
                val required = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                if (required.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) {
                    viewModel.fetchGpsLocation()
                } else permissions.launch(required)
            },
            onDismiss = { viewModel.onSearchQueryChanged(""); close() }
        )
        Panel.PROFILE -> ProfileSelectionDialog(state.activeProfile, state.boat, { profile, boat -> viewModel.changeProfile(profile, boat); close() }, close)
        Panel.FAVORITE -> SaveFavoriteDialog(state.selectedLocation.name, { viewModel.saveCurrentLocationAsFavorite(it); close() }, close)
        Panel.LIMITS -> LimitationsDialog(state.activeProfile, close)
        Panel.INFO -> InfoDialog(close, openPolicy)
        Panel.PRIVACY -> PrivacyDialog(
            onAccept = {
                scope.launch { context.dataStore.edit { it[PRIVACY_ACCEPTED_KEY] = true } }
                close()
            },
            onOpenPolicy = openPolicy
        )
        null -> Unit
    }

    Scaffold(snackbarHost = { SnackbarHost(messages) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BentuMetruMark(32.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.app_name), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = { panel = Panel.PROFILE }) {
                        Text(state.activeProfile.label.substringAfter(' '))
                        Icon(Icons.Default.ExpandMore, null, Modifier.size(18.dp))
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.menu)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.compare)) }, onClick = { menu = false; panel = Panel.PLAN })
                            DropdownMenuItem(text = { Text(stringResource(R.string.alerts)) }, onClick = { menu = false; panel = Panel.ALERTS })
                            DropdownMenuItem(text = { Text(stringResource(R.string.refresh_forecast)) }, onClick = { menu = false; viewModel.refreshData() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.export)) },
                                enabled = state.forecastList.any { it.evaluation != null },
                                onClick = { menu = false; export() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.model_info)) }, onClick = { menu = false; panel = Panel.LIMITS })
                            DropdownMenuItem(text = { Text(stringResource(R.string.privacy)) }, onClick = { menu = false; openPolicy() })
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.info)) },
                                trailingIcon = {
                                    Text(stringResource(R.string.version, BuildConfig.VERSION_NAME),
                                        style = MaterialTheme.typography.labelMedium)
                                },
                                onClick = { menu = false; panel = Panel.INFO }
                            )
                        }
                    }
                }
                val spot = state.selectedLocation
                val favorite = state.favorites.any { it.isSameSpot(spot) }
                Surface(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), shape = RoundedCornerShape(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).clickable { panel = Panel.SEARCH }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Search, stringResource(R.string.location_hint), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(spot.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                                overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        }
                        IconButton(enabled = !state.isLoading, onClick = {
                            if (favorite) viewModel.removeCurrentLocationFromFavorites() else panel = Panel.FAVORITE
                        }) {
                            Icon(if (favorite) Icons.Default.Star else Icons.Default.StarBorder,
                                if (favorite) stringResource(R.string.remove_favorite) else stringResource(R.string.save_favorite))
                        }
                    }
                }
                ForecastDashboard(state, onRefresh = { viewModel.refreshData() }, onLimits = { panel = Panel.LIMITS }, onNight = viewModel::setNight)
            }
        }
    }
}

@Composable
private fun LocationDialog(
    state: SailingUiState,
    onQuery: (String) -> Unit,
    onSelect: (LocationItem) -> Unit,
    onMap: () -> Unit,
    onGps: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.location)) },
        text = {
            LazyColumn {
                item {
                    OutlinedTextField(
                        value = state.searchQuery, onValueChange = onQuery, singleLine = true,
                        label = { Text(stringResource(R.string.location_search)) },
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onQuery("") }) { Icon(Icons.Default.Close, stringResource(R.string.clear_search)) }
                            }
                        }
                    )
                    if (BuildConfig.HAS_MAPS_KEY) {
                        TextButton(onClick = onMap) { Text(stringResource(R.string.map_pick)) }
                    }
                    TextButton(onClick = onGps) {
                        Icon(Icons.Default.MyLocation, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.my_location))
                    }
                }
                val showFavorites = state.searchQuery.isBlank()
                item {
                    when {
                        state.isSearching -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        state.searchFailed -> TextButton(onClick = { onQuery(state.searchQuery) }) { Text(stringResource(R.string.failed_search)) }
                        showFavorites && state.favorites.isNotEmpty() -> Text(stringResource(R.string.favorites), fontWeight = FontWeight.Bold)
                        showFavorites -> Unit
                        state.searchQuery.trim().length < 2 -> Text(stringResource(R.string.short_search))
                        state.searchResults.isEmpty() -> Text(stringResource(R.string.no_results))
                    }
                }
                items(if (showFavorites) state.favorites else state.searchResults) { spot ->
                    Text(spot.displayName, Modifier.fillMaxWidth().clickable { onSelect(spot) }.padding(vertical = 16.dp))
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } }
    )
}
