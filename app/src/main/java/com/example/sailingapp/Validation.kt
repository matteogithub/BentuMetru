package com.example.sailingapp

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.SnackbarHostState
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Intentionally excludes search terms, coordinates, names and identifiers.
internal fun SailingUiState.validationCsv(): String = buildString {
    val downloaded = updatedAt ?: return@buildString
    appendLine("download_utc,hour_utc,profile,type,length_m,wind_kn,gust_kn,dir_deg,wave_m,period_s,code,v2,wind_only,thrust,control,sea,cause,version")
    val thresholds = activeProfile.thresholds
    for (row in forecastList) {
        val rating = row.evaluation ?: continue
        val w = row.windSpeed
        val windOnly = evaluateV2(w, w, 0.0, null, false, thresholds, boat).flag
        appendLine(listOf(downloaded, row.start.toInstant(), activeProfile.code, boat.type.code,
            boat.waterline, w, row.windGust, row.windDirDegrees, row.wave, row.wavePeriod,
            row.weatherCode, rating.flag.name, windOnly.name,
            rating.thrust, rating.control, rating.sea, rating.cause, BuildConfig.VERSION_NAME).joinToString(",") { it?.toString().orEmpty() })
    }
}

@Composable
fun rememberExport(state: SailingUiState, messages: SnackbarHostState): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ok = stringResource(R.string.export_ok)
    val fail = stringResource(R.string.export_fail)
    var csv by rememberSaveable { mutableStateOf("") }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val text = csv
        csv = ""
        if (uri != null && text.isNotEmpty()) scope.launch {
            val success = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use { it.write(text) } != null
                } catch (_: IOException) { false } catch (_: SecurityException) { false }
            }
            messages.showSnackbar(if (success) ok else fail)
        }
    }
    return {
        csv = state.validationCsv()
        create.launch("BentuMetru-${state.updatedAt?.epochSecond}.csv")
    }
}
