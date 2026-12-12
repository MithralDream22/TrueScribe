package app.margin.reader.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF1F3A5F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E3F7),
    onPrimaryContainer = Color(0xFF0B1D33),
    secondary = Color(0xFFE4572E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDBD0),
    onSecondaryContainer = Color(0xFF3A0B00),
    tertiary = Color(0xFF8A6D1E),
    background = Color(0xFFF6F3EE),
    onBackground = Color(0xFF1B1B1F),
    surface = Color(0xFFFBF9F6),
    onSurface = Color(0xFF1B1B1F),
    surfaceVariant = Color(0xFFE9E4DC),
    onSurfaceVariant = Color(0xFF4A4740),
    surfaceContainer = Color(0xFFF1EDE6),
    surfaceContainerHigh = Color(0xFFEBE6DE),
    outline = Color(0xFF7C776E),
    outlineVariant = Color(0xFFD3CDC3),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA9C7EE),
    onPrimary = Color(0xFF0B1D33),
    primaryContainer = Color(0xFF2B4A72),
    onPrimaryContainer = Color(0xFFD6E3F7),
    secondary = Color(0xFFFFB59E),
    onSecondary = Color(0xFF5E1700),
    secondaryContainer = Color(0xFF7D2B12),
    background = Color(0xFF141416),
    surface = Color(0xFF1A1A1D),
    surfaceVariant = Color(0xFF2E2D2A),
    surfaceContainer = Color(0xFF202023),
    surfaceContainerHigh = Color(0xFF2A2A2E),
    outlineVariant = Color(0xFF45433F),
)

@Composable
fun MarginTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
