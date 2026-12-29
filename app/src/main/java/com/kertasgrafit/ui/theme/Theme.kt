package com.kertasgrafit.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val KertasGrafitColorScheme = darkColorScheme(
    primary = AmberPrimary,
    onPrimary = AmberOnPrimary,
    primaryContainer = AmberPrimaryContainer,
    onPrimaryContainer = AmberOnPrimaryContainer,
    secondary = EspressoOnSecondaryContainer,
    onSecondary = EspressoSurface,
    secondaryContainer = EspressoSecondaryContainer,
    onSecondaryContainer = EspressoOnSecondaryContainer,
    tertiary = SageTertiary,
    error = CoralError,
    background = EspressoBg,
    onBackground = EspressoOnSurface,
    surface = EspressoSurface,
    onSurface = EspressoOnSurface,
    onSurfaceVariant = EspressoOnSurfaceVariant,
    surfaceContainer = EspressoSurfaceContainer,
    surfaceContainerHigh = EspressoSurfaceContainerHigh,
    surfaceContainerHighest = EspressoSurfaceContainerHighest,
    outlineVariant = EspressoOutlineVariant
)

private val KertasGrafitShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun KertasGrafitTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KertasGrafitColorScheme,
        typography = KertasGrafitTypography,
        shapes = KertasGrafitShapes,
        content = content
    )
}
