package com.submail.vault.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SubMailPalette {
    val Slate0 = Color(0xFFF7F8FA)
    val Slate100 = Color(0xFFEEF0F4)
    val Slate900 = Color(0xFF16191F)
    val Slate950 = Color(0xFF0E1013)
    val TextDark = Color(0xFF111827)
    val TextDarkMuted = Color(0xFF525B6B)
    val TextLight = Color(0xFFF3F4F6)
    val TextLightMuted = Color(0xFF9CA3AF)
    val Teal600 = Color(0xFF0F766E)
    val Teal300 = Color(0xFF5EEAD4)
    val Amber600 = Color(0xFFB45309)
    val Amber300 = Color(0xFFFCD34D)
    val ErrorLight = Color(0xFFB91C1C)
    val ErrorDark = Color(0xFFFCA5A5)
}

private val LightColors = lightColorScheme(
    primary = SubMailPalette.Teal600,
    onPrimary = Color.White,
    secondary = SubMailPalette.Amber600,
    onSecondary = Color.White,
    background = SubMailPalette.Slate0,
    onBackground = SubMailPalette.TextDark,
    surface = SubMailPalette.Slate0,
    onSurface = SubMailPalette.TextDark,
    surfaceContainer = SubMailPalette.Slate100,
    onSurfaceVariant = SubMailPalette.TextDarkMuted,
    error = SubMailPalette.ErrorLight
)

private val DarkColors = darkColorScheme(
    primary = SubMailPalette.Teal300,
    onPrimary = SubMailPalette.Slate950,
    secondary = SubMailPalette.Amber300,
    onSecondary = SubMailPalette.Slate950,
    background = SubMailPalette.Slate950,
    onBackground = SubMailPalette.TextLight,
    surface = SubMailPalette.Slate950,
    onSurface = SubMailPalette.TextLight,
    surfaceContainer = SubMailPalette.Slate900,
    onSurfaceVariant = SubMailPalette.TextLightMuted,
    error = SubMailPalette.ErrorDark
)

@Composable
fun SubMailTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
