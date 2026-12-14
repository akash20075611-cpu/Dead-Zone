package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DeadzoneColorScheme = darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = TextPrimary,
    primaryContainer = CrimsonMuted,
    onPrimaryContainer = TextPrimary,
    secondary = AmberAccent,
    onSecondary = ObsidianBg,
    secondaryContainer = TacticalSlate,
    onSecondaryContainer = AmberAccent,
    tertiary = TacticalCyan,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = GunmetalSurface,
    onSurface = TextPrimary,
    surfaceVariant = TacticalSlate,
    onSurfaceVariant = TextSecondary,
    outline = SteelBorder,
    error = CrimsonPrimary,
    onError = TextPrimary
)

private val DeadzoneShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun DeadzoneTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DeadzoneColorScheme,
        typography = DeadzoneTypography,
        shapes = DeadzoneShapes,
        content = content
    )
}
