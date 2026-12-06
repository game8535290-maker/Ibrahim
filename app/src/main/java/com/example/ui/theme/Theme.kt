package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ApexColorScheme = darkColorScheme(
    primary = VipGold,
    onPrimary = ObsidianBg,
    primaryContainer = CarbonElevated,
    onPrimaryContainer = TextPrimary,
    secondary = ElectricBlue,
    onSecondary = ObsidianBg,
    tertiary = RacingOrange,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonElevated,
    onSurfaceVariant = TextSecondary,
    outline = CarbonBorder
)

@Composable
fun ApexDriveTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ApexColorScheme,
        typography = AppTypography,
        content = content
    )
}
