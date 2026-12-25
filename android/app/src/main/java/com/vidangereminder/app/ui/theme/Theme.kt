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
    val success: Color,
    val successSoft: Color,
    val highlight: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val navBar: Color,
    val track: Color,
)

val DarkPalette = VidangePalette(
    background = Color(0xFF111318),
    panel = Color(0xFF1C2028),
    panelElevated = Color(0xFF252A34),
    border = Color(0xFF363D49),
    textPrimary = Color(0xFFF3F5FA),
    textMuted = Color(0xFFB1BACB),
    accent = Color(0xFF8AB8FF),
    accentOn = Color(0xFF102340),
    accentSoft = Color(0x268AB8FF),
    success = Color(0xFF75D9AD),
    successSoft = Color(0x2675D9AD),
    highlight = Color(0xFFB8A9FF),
    warning = Color(0xFFFFC178),
    warningSoft = Color(0x26FFC178),
    danger = Color(0xFFFF929C),
    dangerSoft = Color(0x26FF929C),
    navBar = Color(0xF21C2028),
    track = Color(0xFF363D49),
)

val LightPalette = VidangePalette(
    background = Color(0xFFF5F6F9),
    panel = Color(0xFFFFFFFF),
    panelElevated = Color(0xFFEDF1F8),
    border = Color(0xFFD5DBE5),
    textPrimary = Color(0xFF192333),
    textMuted = Color(0xFF526075),
    accent = Color(0xFF005BC4),
    accentOn = Color(0xFFFFFFFF),
    accentSoft = Color(0x1A005BC4),
    success = Color(0xFF08734D),
    successSoft = Color(0x1A08734D),
    highlight = Color(0xFF6550B8),
    warning = Color(0xFF925000),
    warningSoft = Color(0x1FE6A34C),
    danger = Color(0xFFB4233C),
    dangerSoft = Color(0x1FB4233C),
    navBar = Color(0xF0FFFFFF),
    track = Color(0xFFD5DBE5),
)

val LocalVidangePalette = staticCompositionLocalOf { DarkPalette }

@Composable
fun VidangeTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val dark = themeMode == ThemeMode.DARK || (themeMode == ThemeMode.SYSTEM && androidx.compose.foundation.isSystemInDarkTheme())
    val palette = if (dark) DarkPalette else LightPalette
    val colorScheme = if (dark) {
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
            onSurfaceVariant = palette.textMuted,
            surfaceVariant = palette.panelElevated,
            surfaceContainer = palette.panelElevated,
            surfaceContainerHigh = palette.panelElevated,
            outline = palette.textMuted,
            outlineVariant = palette.border,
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
            onSurfaceVariant = palette.textMuted,
            surfaceVariant = palette.panelElevated,
            surfaceContainer = palette.panelElevated,
            surfaceContainerHigh = palette.panelElevated,
            outline = palette.textMuted,
            outlineVariant = palette.border,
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
