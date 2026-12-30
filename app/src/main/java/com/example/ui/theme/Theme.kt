package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FrameCutDarkColorScheme = darkColorScheme(
    primary = CoralPrimary,
    onPrimary = ObsidianBg,
    primaryContainer = CoralContainer,
    onPrimaryContainer = OnCoralContainer,
    secondary = CyanAi,
    onSecondary = ObsidianBg,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = OnCyanContainer,
    tertiary = CaptionViolet,
    onTertiary = InkPrimary,
    tertiaryContainer = CaptionContainer,
    onTertiaryContainer = InkPrimary,
    background = ObsidianBg,
    onBackground = InkPrimary,
    surface = ObsidianSurface,
    onSurface = InkPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = ObsidianBorder,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorderSubtle,
    error = StatusError,
    onError = ObsidianBg,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
)

val FrameCutShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun FrameCutTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = FrameCutDarkColorScheme,
        typography = FrameCutTypography,
        shapes = FrameCutShapes,
        content = content,
    )
}
