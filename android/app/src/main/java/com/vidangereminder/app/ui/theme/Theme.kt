package com.vidangereminder.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.vidangereminder.app.model.ThemeMode

@Immutable
data class VidangePalette(
    val background: Color,
    val panel: Color,
    val panelElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentOn: Color,
    val accentSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val navBar: Color,
    val track: Color,
)

val DarkPalette = VidangePalette(
    background = Color(0xFF0C1110),
    panel = Color(0xFF151D1A),
    panelElevated = Color(0xFF1A231F),
    border = Color(0x14E8F8EC),
    textPrimary = Color(0xFFF3F6F1),
    textMuted = Color(0xFF8E9B93),
    accent = Color(0xFFA8DDA9),
    accentOn = Color(0xFF0E1911),
    accentSoft = Color(0x1FA8DDA9),
    warning = Color(0xFFF2B86D),
    warningSoft = Color(0x1FF5AA56),
    danger = Color(0xFFFA8B84),
    dangerSoft = Color(0x21F26E67),
    navBar = Color(0xE60E1411),
    track = Color(0x14FFFFFF),
)

val LightPalette = VidangePalette(
    background = Color(0xFFF4F7F2),
    panel = Color(0xFFFFFFFF),
    panelElevated = Color(0xFFF6F9F5),
    border = Color(0x14172B1F),
    textPrimary = Color(0xFF1C2420),
    textMuted = Color(0xFF6B7A70),
    accent = Color(0xFF306A3D),
    accentOn = Color(0xFFFFFFFF),
    accentSoft = Color(0x1A448C4E),
    warning = Color(0xFFC27A1E),
    warningSoft = Color(0x1FF5AA56),
    danger = Color(0xFFC9443C),
    dangerSoft = Color(0x1CF26E67),
    navBar = Color(0xF0FFFFFF),
    track = Color(0x14172B1F),
)

val LocalVidangePalette = staticCompositionLocalOf { DarkPalette }

@Composable
fun VidangeTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val palette = if (themeMode == ThemeMode.DARK) DarkPalette else LightPalette
    val colorScheme = if (themeMode == ThemeMode.DARK) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentOn,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.panel,
            onSurface = palette.textPrimary,
            error = palette.danger,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentOn,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.panel,
            onSurface = palette.textPrimary,
            error = palette.danger,
        )
    }

    CompositionLocalProvider(LocalVidangePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
