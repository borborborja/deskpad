package com.deskpad.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF07111E)
val InkRaised = Color(0xFF0E1B2B)
val Panel = Color(0xFF122235)
val Mint = Color(0xFF72E6C1)
val MintSoft = Color(0xFFB3F4DE)
val Sky = Color(0xFF82B7FF)
val TextPrimary = Color(0xFFF4F8FF)
val TextMuted = Color(0xFF9EADBE)
val Warning = Color(0xFFFFCA72)

private val DeskpadColors = darkColorScheme(
    primary = Mint,
    onPrimary = Ink,
    primaryContainer = Color(0xFF174C42),
    onPrimaryContainer = MintSoft,
    secondary = Sky,
    background = Ink,
    onBackground = TextPrimary,
    surface = InkRaised,
    onSurface = TextPrimary,
    surfaceVariant = Panel,
    onSurfaceVariant = TextMuted,
    outline = Color(0xFF34485E),
    error = Color(0xFFFFB4AB),
)

@Composable
fun DeskpadTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DeskpadColors,
        typography = MaterialTheme.typography,
        content = content,
    )
}

