package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val WorkforceDarkColorScheme = darkColorScheme(
    primary = BrandBlue,
    onPrimary = TextPrimary,
    primaryContainer = BrandBlueDim,
    onPrimaryContainer = BrandBlueBright,
    secondary = BrandViolet,
    onSecondary = TextPrimary,
    secondaryContainer = BrandVioletDim,
    onSecondaryContainer = BrandVioletBright,
    tertiary = StatusCyan,
    onTertiary = BgVoid,
    tertiaryContainer = StatusCyanContainer,
    onTertiaryContainer = StatusCyan,
    background = BgCharcoal,
    onBackground = TextPrimary,
    surface = SurfaceObsidian,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = BgVoid,
    surfaceContainerLow = BgCharcoal,
    surfaceContainer = SurfaceObsidian,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceHigh,
    outline = BorderSubtle,
    outlineVariant = BorderGlow,
    error = StatusError,
    onError = TextPrimary,
    errorContainer = StatusErrorContainer,
    onErrorContainer = StatusError,
)

private val WorkforceShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun AIWorkforceTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = WorkforceDarkColorScheme,
        typography = Typography,
        shapes = WorkforceShapes,
        content = content
    )
}
