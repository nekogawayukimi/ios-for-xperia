package fr.librexperia.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Palette du système visuel « Libre Xperia » (voir cahier des charges, Direction visuelle). */
@Immutable
data class LibreColors(
    val isDark: Boolean,
    val background: Color,
    val cell: Color,
    val cellPressed: Color,
    val separator: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val green: Color,
    val red: Color,
    val orange: Color,
    val yellow: Color,
    val fill: Color,
    val barGlass: Color,
    val barGlassBorder: Color,
)

object LibrePalette {
    val Accent = Color(0xFF2F7BF6)
    val AccentDark = Color(0xFF3D8BFF)
    val Green = Color(0xFF34C77B)
    val Red = Color(0xFFEB3B3B)
    val Orange = Color(0xFFFF9F43)
    val Yellow = Color(0xFFFFD45C)
    val LightBackground = Color(0xFFF2F3F7)
    val LightText = Color(0xFF111318)
    val DarkCell = Color(0xFF1C1C21)
}

val DarkLibreColors = LibreColors(
    isDark = true,
    background = Color.Black,
    cell = LibrePalette.DarkCell,
    cellPressed = Color(0xFF2A2A31),
    separator = Color(0xFF2C2D33),
    textPrimary = Color(0xFFF2F3F7),
    textSecondary = Color(0xFF9A9BA3),
    textTertiary = Color(0xFF6E6F78),
    accent = LibrePalette.AccentDark,
    green = LibrePalette.Green,
    red = Color(0xFFFF5A55),
    orange = LibrePalette.Orange,
    yellow = LibrePalette.Yellow,
    fill = Color(0xFF2C2D33),
    barGlass = Color(0xB82C2E36),
    barGlassBorder = Color(0x1FFFFFFF),
)

val LightLibreColors = LibreColors(
    isDark = false,
    background = LibrePalette.LightBackground,
    cell = Color.White,
    cellPressed = Color(0xFFE6E7EC),
    separator = Color(0xFFE1E2E8),
    textPrimary = LibrePalette.LightText,
    textSecondary = Color(0xFF62656F),
    textTertiary = Color(0xFF8D909A),
    accent = LibrePalette.Accent,
    green = LibrePalette.Green,
    red = LibrePalette.Red,
    orange = Color(0xFFF08A24),
    yellow = Color(0xFFF2A93B),
    fill = Color(0xFFE6E7EC),
    barGlass = Color(0xC7FFFFFF),
    barGlassBorder = Color(0x14000000),
)

val LocalLibreColors = staticCompositionLocalOf { DarkLibreColors }
