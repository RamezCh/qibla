package app.qibla.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF0B6B50), onPrimary = Color.White,
    secondaryContainer = Color(0xFFD3E8DF), onSecondaryContainer = Color(0xFF0A3B2D),
    background = Color(0xFFFAFAF7), surface = Color(0xFFFAFAF7), onBackground = Color(0xFF171A19), onSurface = Color(0xFF171A19),
    onSurfaceVariant = Color(0xFF59605D), outlineVariant = Color(0xFFD5D9D6), error = Color(0xFFA63A1E), tertiary = Color(0xFF7A5500),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF5FD3A8), onPrimary = Color(0xFF00382A),
    secondaryContainer = Color(0xFF1F4A3C), onSecondaryContainer = Color(0xFFD3E8DF),
    background = Color(0xFF0E1211), surface = Color(0xFF0E1211), onBackground = Color(0xFFECEFED), onSurface = Color(0xFFECEFED),
    onSurfaceVariant = Color(0xFFA5ADA9), outlineVariant = Color(0xFF333A37), error = Color(0xFFFF9B80), tertiary = Color(0xFFF0C063),
)

@Composable
fun QiblaTheme(content: @Composable () -> Unit) =
    MaterialTheme(if (isSystemInDarkTheme()) Dark else Light) { Surface(content = content) }
