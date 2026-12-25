package com.example.sailingapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Foam,
    onPrimary = DeepBlue,
    primaryContainer = Ocean,
    onPrimaryContainer = Color.White,
    secondary = Mist,
    background = Color(0xFF071923),
    onBackground = Color(0xFFF0F7FA),
    surface = Color(0xFF102934),
    onSurface = Color(0xFFF0F7FA),
    surfaceVariant = Color(0xFF1E3947),
    onSurfaceVariant = Color(0xFFB7CFD9),
    surfaceContainer = Color(0xFF16313E),
    surfaceContainerHigh = Color(0xFF1E3947),
    surfaceContainerHighest = Color(0xFF254453),
    outlineVariant = Color(0xFF31505E)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF006B70),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC5F1EC),
    onPrimaryContainer = Color(0xFF004D50),
    secondary = Ocean,
    background = Color(0xFFF0F5F7),
    onBackground = DeepBlue,
    surface = Color.White,
    onSurface = DeepBlue,
    surfaceVariant = Color(0xFFE2EDF1),
    onSurfaceVariant = Color(0xFF486373),
    surfaceContainer = Color(0xFFEAF2F5),
    surfaceContainerHigh = Color(0xFFF5FAFB),
    surfaceContainerHighest = Color(0xFFE1EDF0),
    outlineVariant = Color(0xFFD8E5EA)
)

@Composable
fun BentuMetruTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme, content = content)
}
