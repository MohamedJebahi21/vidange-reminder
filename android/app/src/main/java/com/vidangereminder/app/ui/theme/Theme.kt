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
    background = Color(0xFF101C20),
    panel = Color(0xFF192A30),
    panelElevated = Color(0xFF22363C),
    border = Color(0xFF344B53),
    textPrimary = Color(0xFFF1F6F5),
    textMuted = Color(0xFFAEC1C4),
    accent = Color(0xFF73D8BC),
    accentOn = Color(0xFF102A24),
    accentSoft = Color(0x2673D8BC),
    highlight = Color(0xFF91B9E8),
    warning = Color(0xFFFFC178),
    warningSoft = Color(0x26FFC178),
    danger = Color(0xFFFF929C),
    dangerSoft = Color(0x26FF929C),
    navBar = Color(0xF2192A30),
    track = Color(0xFF344B53),
)

val LightPalette = VidangePalette(
    background = Color(0xFFF2F5F2),
    panel = Color(0xFFFCFDFC),
    panelElevated = Color(0xFFE4EFEB),
    border = Color(0xFFCADAD5),
    textPrimary = Color(0xFF182E30),
    textMuted = Color(0xFF4D6566),
    accent = Color(0xFF006B58),
    accentOn = Color(0xFFFFFFFF),
    accentSoft = Color(0x1A006B58),
    highlight = Color(0xFF315EA8),
    warning = Color(0xFF925000),
    warningSoft = Color(0x1FE6A34C),
    danger = Color(0xFFB4233C),
    dangerSoft = Color(0x1FB4233C),
    navBar = Color(0xF0FFFFFF),
    track = Color(0xFFCADAD5),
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
