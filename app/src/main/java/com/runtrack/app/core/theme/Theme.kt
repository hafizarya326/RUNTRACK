package com.runtrack.app.core.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class RunTrackExtendedColors(
    val success: Color = RunTrackSuccess,
    val successSubtle: Color = RunTrackSuccessSubtle,
    val accentSubtle: Color = RunTrackAccentSubtle,
    val surfaceElevated: Color = RunTrackSurfaceElevated
)

private val LocalRunTrackExtendedColors = staticCompositionLocalOf { RunTrackExtendedColors() }

private val RunTrackDarkColorScheme = darkColorScheme(
    primary = RunTrackAccent,
    onPrimary = RunTrackOnAccent,
    primaryContainer = RunTrackAccentSubtle,
    onPrimaryContainer = RunTrackAccent,
    secondary = RunTrackSuccess,
    onSecondary = RunTrackBackground,
    secondaryContainer = RunTrackSuccessSubtle,
    onSecondaryContainer = RunTrackSuccess,
    background = RunTrackBackground,
    onBackground = RunTrackTextPrimary,
    surface = RunTrackSurface,
    onSurface = RunTrackTextPrimary,
    surfaceVariant = RunTrackSurfaceElevated,
    onSurfaceVariant = RunTrackTextSecondary,
    outline = RunTrackOutline,
    outlineVariant = RunTrackOutline,
    error = RunTrackError,
    onError = RunTrackOnError
)

@Composable
fun RunTrackTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalRunTrackExtendedColors provides RunTrackExtendedColors()
    ) {
        MaterialTheme(
            colorScheme = RunTrackDarkColorScheme,
            typography = RunTrackTypography,
            content = content
        )
    }
}

object RunTrackTheme {
    val extendedColors: RunTrackExtendedColors
        @Composable
        get() = LocalRunTrackExtendedColors.current
}
