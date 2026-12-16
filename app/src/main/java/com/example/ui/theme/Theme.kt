package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val MaxHudColorScheme = darkColorScheme(
    primary = HudCyanPrimary,
    onPrimary = HudVoidBackground,
    primaryContainer = HudSurfaceElevated,
    onPrimaryContainer = HudCyanGlow,
    secondary = HudTealAccent,
    onSecondary = HudVoidBackground,
    secondaryContainer = HudDeepSlate,
    onSecondaryContainer = HudTealAccent,
    tertiary = HudAmberThinking,
    onTertiary = HudVoidBackground,
    background = HudVoidBackground,
    onBackground = HudTextPrimary,
    surface = HudSurface,
    onSurface = HudTextPrimary,
    surfaceVariant = HudSurfaceElevated,
    onSurfaceVariant = HudTextSecondary,
    outline = HudBorderSubtle,
    outlineVariant = HudCyanDim,
    error = HudCoralError,
    onError = HudVoidBackground
)

@Composable
fun MaxTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MaxHudColorScheme,
        typography = Typography,
        content = content
    )
}
