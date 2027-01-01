package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val WorkforceLightColorScheme = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = BrandBlueDim,
    onPrimaryContainer = BrandBlueBright,
    secondary = BrandViolet,
    onSecondary = Color.White,
    secondaryContainer = BrandVioletDim,
    onSecondaryContainer = BrandVioletBright,
    tertiary = StatusCyan,
    onTertiary = Color.White,
    tertiaryContainer = StatusCyanContainer,
    onTertiaryContainer = StatusCyan,
    background = BgCharcoal,
    onBackground = TextPrimary,
    surface = SurfaceObsidian,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = SurfaceObsidian,
    surfaceContainerLow = BgCharcoal,
    surfaceContainer = BgVoid,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceHigh,
    outline = BorderSubtle,
    outlineVariant = BorderGlow,
    error = StatusError,
    onError = Color.White,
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
        colorScheme = WorkforceLightColorScheme,
        typography = Typography,
        shapes = WorkforceShapes,
        content = content
    )
}
