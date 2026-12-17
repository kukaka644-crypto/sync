package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ApexDarkColorScheme = darkColorScheme(
    primary = ApexCrimson,
    onPrimary = TextPrimary,
    primaryContainer = ApexCrimsonDim,
    onPrimaryContainer = TextPrimary,
    secondary = NitroCyan,
    onSecondary = CarbonObsidian,
    secondaryContainer = NitroCyanDim,
    onSecondaryContainer = TextPrimary,
    tertiary = TelemetryGold,
    onTertiary = CarbonObsidian,
    background = CarbonObsidian,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = CarbonObsidian,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = CarbonSurfaceElevated,
    surfaceContainerHigh = CarbonSurfaceHigh,
    outline = CarbonOutline,
    outlineVariant = CarbonOutline,
    error = TelemetryRed,
    onError = TextPrimary
)

val ApexShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ApexDriveTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ApexDarkColorScheme,
        typography = ApexTypography,
        shapes = ApexShapes,
        content = content
    )
}
