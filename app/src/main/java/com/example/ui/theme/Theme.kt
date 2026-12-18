package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PriyaColorScheme = darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = Color.White,
    primaryContainer = CrimsonDark,
    onPrimaryContainer = Color.White,
    secondary = CrimsonBright,
    onSecondary = Color.White,
    secondaryContainer = CharcoalElevated,
    onSecondaryContainer = CrimsonBright,
    tertiary = NeonCyan,
    onTertiary = PureBlack,
    background = PureBlack,
    onBackground = TextPrimary,
    surface = CharcoalDark,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalCard,
    onSurfaceVariant = TextSecondary,
    outline = CrimsonBorder,
    outlineVariant = Color(0x33FFFFFF),
    error = Color(0xFFFF5252),
    onError = Color.White
)

@Composable
fun PriyaTheme(
    darkTheme: Boolean = true, // Always futuristic pure dark
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PriyaColorScheme,
        typography = Typography,
        content = content
    )
}

// Keep backwards-compat alias
@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    PriyaTheme(darkTheme = true, content = content)
}
