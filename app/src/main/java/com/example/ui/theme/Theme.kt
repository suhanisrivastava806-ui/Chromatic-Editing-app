package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ChromaCutDarkColorScheme = darkColorScheme(
    primary = CineCoral,
    onPrimary = ObsidianVoid,
    primaryContainer = CineCoralContainer,
    onPrimaryContainer = CrispWhite,
    secondary = StudioCyan,
    onSecondary = ObsidianVoid,
    secondaryContainer = StudioCyanContainer,
    onSecondaryContainer = CrispWhite,
    tertiary = AmberGold,
    onTertiary = ObsidianVoid,
    tertiaryContainer = AmberGoldContainer,
    onTertiaryContainer = CrispWhite,
    background = ObsidianVoid,
    onBackground = CrispWhite,
    surface = StudioSlate,
    onSurface = CrispWhite,
    surfaceVariant = DeckSurface,
    onSurfaceVariant = MutedSilver,
    surfaceContainerLow = StudioSlate,
    surfaceContainer = DeckSurface,
    surfaceContainerHigh = ElevatedCard,
    surfaceContainerHighest = SurfaceBright,
    outline = OutlineSubtle,
    outlineVariant = DimSlate,
    error = ErrorRose,
    onError = ObsidianVoid,
)

private val ChromaCutShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ChromaCutTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ChromaCutDarkColorScheme,
        typography = StudioTypography,
        shapes = ChromaCutShapes,
        content = content
    )
}
