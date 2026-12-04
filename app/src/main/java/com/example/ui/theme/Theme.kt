package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PulseBeatColorScheme = darkColorScheme(
    primary = PbEmerald,
    onPrimary = PbTextOnEmerald,
    primaryContainer = PbEmeraldSubtle,
    onPrimaryContainer = PbEmerald,
    secondary = PbEmeraldActive,
    onSecondary = PbTextOnEmerald,
    background = PbCanvas,
    onBackground = PbTextPrimary,
    surface = PbElevatedCard,
    onSurface = PbTextPrimary,
    surfaceVariant = PbInteractiveSurface,
    onSurfaceVariant = PbTextSecondary,
    outline = PbCardBorder,
    error = PbDestructiveRed,
    onError = PbTextOnEmerald
)

@Composable
fun PulseBeatTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PulseBeatColorScheme,
        typography = Typography,
        content = content
    )
}
