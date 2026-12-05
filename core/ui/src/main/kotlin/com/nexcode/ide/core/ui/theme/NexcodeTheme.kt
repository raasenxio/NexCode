package com.nexcode.ide.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

private val NexcodeDarkMaterialScheme = darkColorScheme(
    primary = NexcodePalette.BluePrimary,
    onPrimary = NexcodePalette.TextPrimary,
    primaryContainer = NexcodePalette.SurfaceElevated,
    onPrimaryContainer = NexcodePalette.BlueLuminous,
    secondary = NexcodePalette.BlueSoft,
    onSecondary = NexcodePalette.BackgroundPrimary,
    secondaryContainer = NexcodePalette.Panel,
    onSecondaryContainer = NexcodePalette.TextPrimary,
    tertiary = NexcodePalette.BlueLuminous,
    onTertiary = NexcodePalette.BackgroundPrimary,
    background = NexcodePalette.BackgroundPrimary,
    onBackground = NexcodePalette.TextPrimary,
    surface = NexcodePalette.BackgroundSecondary,
    onSurface = NexcodePalette.TextPrimary,
    surfaceVariant = NexcodePalette.Panel,
    onSurfaceVariant = NexcodePalette.TextSecondary,
    surfaceContainerLowest = NexcodePalette.BackgroundPrimary,
    surfaceContainerLow = NexcodePalette.BackgroundSecondary,
    surfaceContainer = NexcodePalette.Panel,
    surfaceContainerHigh = NexcodePalette.SurfaceElevated,
    surfaceContainerHighest = NexcodePalette.SurfaceElevated,
    outline = NexcodePalette.Border,
    outlineVariant = NexcodePalette.Border,
    error = NexcodePalette.Error,
    onError = NexcodePalette.TextPrimary,
)

private val NexcodeLightMaterialScheme = lightColorScheme(
    primary = LightNexcodeColors.bluePrimary,
    onPrimary = LightNexcodeColors.panel,
    primaryContainer = LightNexcodeColors.surfaceElevated,
    onPrimaryContainer = LightNexcodeColors.blueLuminous,
    secondary = LightNexcodeColors.blueSoft,
    onSecondary = LightNexcodeColors.panel,
    background = LightNexcodeColors.backgroundPrimary,
    onBackground = LightNexcodeColors.textPrimary,
    surface = LightNexcodeColors.backgroundSecondary,
    onSurface = LightNexcodeColors.textPrimary,
    surfaceVariant = LightNexcodeColors.panel,
    onSurfaceVariant = LightNexcodeColors.textSecondary,
    outline = LightNexcodeColors.border,
    error = LightNexcodeColors.error,
)

object NexcodeTheme {
    val colors: NexcodeColors
        @Composable
        @ReadOnlyComposable
        get() = LocalNexcodeColors.current
}

@Composable
fun NexcodeTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val nexcodeColors = if (darkTheme) DarkNexcodeColors else LightNexcodeColors
    val materialScheme = if (darkTheme) NexcodeDarkMaterialScheme else NexcodeLightMaterialScheme

    CompositionLocalProvider(
        LocalNexcodeColors provides nexcodeColors,
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = NexcodeTypography,
            content = content,
        )
    }
}
