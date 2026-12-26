package io.github.dottorbooom.trovailsocio.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

private val Colors = darkColorScheme(
    primary = Color(0xFFE8B84A),
    onPrimary = Color(0xFF2B1D00),
    primaryContainer = Color(0xFF4A3A12),
    onPrimaryContainer = Color(0xFFFFE3A3),
    secondary = Color(0xFF8CCFB0),
    onSecondary = Color(0xFF06281A),
    secondaryContainer = Color(0xFF244538),
    onSecondaryContainer = Color(0xFFD3F2E2),
    background = Color(0xFF0F1613),
    onBackground = Color(0xFFE9EFEB),
    surface = Color(0xFF0F1613),
    onSurface = Color(0xFFE9EFEB),
    surfaceVariant = Color(0xFF24302A),
    onSurfaceVariant = Color(0xFFB4C2BA),
    surfaceContainerLow = Color(0xFF161F1B),
    surfaceContainer = Color(0xFF1A2420),
    surfaceContainerHigh = Color(0xFF212D27),
    surfaceContainerHighest = Color(0xFF2A3731),
    outline = Color(0xFF6F7F76),
    outlineVariant = Color(0xFF37443D),
    error = Color(0xFFFFB4A8),
)

@Composable
fun TrovaIlSocioTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
    }
}
