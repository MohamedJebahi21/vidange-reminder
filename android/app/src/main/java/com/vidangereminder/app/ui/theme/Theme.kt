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
    val highlight: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val navBar: Color,
    val track: Color,
)

val DarkPalette = VidangePalette(
    background = Color(0xFF0D1624),
    panel = Color(0xFF172438),
    panelElevated = Color(0xFF20334A),
    border = Color(0x264E7599),
    textPrimary = Color(0xFFF1F6FC),
    textMuted = Color(0xFFACBDD0),
    accent = Color(0xFF63E3C5),
    accentOn = Color(0xFF09251F),
    accentSoft = Color(0x2463E3C5),
    highlight = Color(0xFF86AEFF),
    warning = Color(0xFFFFC178),
    warningSoft = Color(0x26FFC178),
    danger = Color(0xFFFF929C),
    dangerSoft = Color(0x26FF929C),
    navBar = Color(0xF2111D2E),
    track = Color(0x244F7190),
)

val LightPalette = VidangePalette(
    background = Color(0xFFF1F5FA),
    panel = Color(0xFFFFFFFF),
    panelElevated = Color(0xFFE4F0F5),
    border = Color(0xFFCBD9E5),
    textPrimary = Color(0xFF17283C),
    textMuted = Color(0xFF50647A),
    accent = Color(0xFF006D70),
    accentOn = Color(0xFFFFFFFF),
    accentSoft = Color(0x1A006D70),
    highlight = Color(0xFF315EA8),
    warning = Color(0xFF925000),
    warningSoft = Color(0x1FE6A34C),
    danger = Color(0xFFB4233C),
    dangerSoft = Color(0x1FB4233C),
    navBar = Color(0xF0FFFFFF),
    track = Color(0xFFCDDBE7),
)

val LocalVidangePalette = staticCompositionLocalOf { DarkPalette }

@Composable
fun VidangeTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val palette = if (themeMode == ThemeMode.DARK) DarkPalette else LightPalette
    val colorScheme = if (themeMode == ThemeMode.DARK) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentOn,
            secondaryContainer = palette.accentSoft,
            onSecondaryContainer = palette.accent,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.accent,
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
            secondaryContainer = palette.accentSoft,
            onSecondaryContainer = palette.accent,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.accent,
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
