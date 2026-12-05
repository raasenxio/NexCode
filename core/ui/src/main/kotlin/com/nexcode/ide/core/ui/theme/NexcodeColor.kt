package com.nexcode.ide.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * NEXCODE BLUE official color palette.
 */
object NexcodePalette {
    val BackgroundPrimary = Color(0xFF101318)
    val BackgroundSecondary = Color(0xFF171C24)
    val Panel = Color(0xFF1B222C)
    val SurfaceElevated = Color(0xFF222B36)

    val BluePrimary = Color(0xFF1689E8)
    val BlueLuminous = Color(0xFF35A9FF)
    val BlueSoft = Color(0xFF82AAFF)

    val TextPrimary = Color(0xFFE6EDF5)
    val TextSecondary = Color(0xFF98A5B5)
    val Border = Color(0xFF303A47)

    // Harmonized IDE semantic indicators
    val Success = Color(0xFF3FB950)
    val Warning = Color(0xFFD29922)
    val Error = Color(0xFFF85149)
    val Muted = Color(0xFF637082)
}

@Immutable
data class NexcodeColors(
    val backgroundPrimary: Color,
    val backgroundSecondary: Color,
    val panel: Color,
    val surfaceElevated: Color,
    val bluePrimary: Color,
    val blueLuminous: Color,
    val blueSoft: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val muted: Color,
    val isDark: Boolean,
)

val DarkNexcodeColors = NexcodeColors(
    backgroundPrimary = NexcodePalette.BackgroundPrimary,
    backgroundSecondary = NexcodePalette.BackgroundSecondary,
    panel = NexcodePalette.Panel,
    surfaceElevated = NexcodePalette.SurfaceElevated,
    bluePrimary = NexcodePalette.BluePrimary,
    blueLuminous = NexcodePalette.BlueLuminous,
    blueSoft = NexcodePalette.BlueSoft,
    textPrimary = NexcodePalette.TextPrimary,
    textSecondary = NexcodePalette.TextSecondary,
    border = NexcodePalette.Border,
    success = NexcodePalette.Success,
    warning = NexcodePalette.Warning,
    error = NexcodePalette.Error,
    muted = NexcodePalette.Muted,
    isDark = true,
)

val LightNexcodeColors = NexcodeColors(
    backgroundPrimary = Color(0xFFF4F7FA),
    backgroundSecondary = Color(0xFFEAEFF5),
    panel = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFE2E8F0),
    bluePrimary = Color(0xFF1689E8),
    blueLuminous = Color(0xFF0E74C9),
    blueSoft = Color(0xFF3B7DD8),
    textPrimary = Color(0xFF141B24),
    textSecondary = Color(0xFF526071),
    border = Color(0xFFCBD5E1),
    success = Color(0xFF1A7F37),
    warning = Color(0xFF9A6700),
    error = Color(0xFFCF222E),
    muted = Color(0xFF7B8794),
    isDark = false,
)

val LocalNexcodeColors = staticCompositionLocalOf { DarkNexcodeColors }
