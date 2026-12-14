package com.skriptor.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/*
 * Skriptor — eigene, kuehle Palette (bewusst anders als die warme Papier-
 * Optik der Weboberflaeche): Tiefblau als Marke, Mint als Zweitstimme.
 * Die Sprecherfarben sind das einzige laute Element im Transkript.
 */

private val Indigo = Color(0xFF2F3E9E)
private val IndigoLight = Color(0xFFAEB8FF)
private val Mint = Color(0xFF1F8A70)
private val MintLight = Color(0xFF7FD9BE)

private val LightColors = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE1FF),
    onPrimaryContainer = Color(0xFF0A1560),
    secondary = Mint,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFF2E6),
    onSecondaryContainer = Color(0xFF04322A),
    background = Color(0xFFF3F5FB),
    onBackground = Color(0xFF171B2B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF171B2B),
    surfaceVariant = Color(0xFFE6E9F4),
    onSurfaceVariant = Color(0xFF4A4F63),
    outline = Color(0xFFB4B9CB),
    error = Color(0xFFB3261E),
)

private val DarkColors = darkColorScheme(
    primary = IndigoLight,
    onPrimary = Color(0xFF0A1560),
    primaryContainer = Color(0xFF212C7A),
    onPrimaryContainer = Color(0xFFDDE1FF),
    secondary = MintLight,
    onSecondary = Color(0xFF04322A),
    secondaryContainer = Color(0xFF0E5A4A),
    onSecondaryContainer = Color(0xFFCFF2E6),
    background = Color(0xFF0F1320),
    onBackground = Color(0xFFE4E6F0),
    surface = Color(0xFF171C2B),
    onSurface = Color(0xFFE4E6F0),
    surfaceVariant = Color(0xFF262C40),
    onSurfaceVariant = Color(0xFFC0C5D8),
    outline = Color(0xFF6B7189),
    error = Color(0xFFFFB4AB),
)

/** Sprecherpalette — untereinander klar unterscheidbar, hell wie dunkel lesbar. */
val SpeakerPalette: List<Color> = listOf(
    Color(0xFFE05A3A),
    Color(0xFF2F80ED),
    Color(0xFF27AE60),
    Color(0xFFC2429B),
    Color(0xFFE0A800),
    Color(0xFF7B4FE0),
    Color(0xFF17A2B8),
    Color(0xFFC0392B),
)

fun speakerColor(index: Int): Color = SpeakerPalette[((index % SpeakerPalette.size) + SpeakerPalette.size) % SpeakerPalette.size]

@Composable
fun SkriptorTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
