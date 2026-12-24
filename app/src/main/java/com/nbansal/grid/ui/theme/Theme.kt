package com.nbansal.grid.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightGridColors = GridColors(StationeryMuted, StationeryLine, StationeryAccent, StationeryInk, StationeryDesk)
private val DarkGridColors = GridColors(DarkroomMuted, DarkroomLine, DarkroomAccent, Color.White, DarkroomDesk)

val LocalGridColors = staticCompositionLocalOf { LightGridColors }

private val LightScheme = lightColorScheme(
    primary = StationeryInk,
    onPrimary = StationeryBackground,
    secondaryContainer = StationeryDesk,
    onSecondaryContainer = StationeryInk,
    background = StationeryBackground,
    onBackground = StationeryInk,
    surface = StationerySurface,
    onSurface = StationeryInk,
    surfaceContainerLow = StationerySurface,
    surfaceContainer = StationerySurface,
    surfaceContainerHigh = StationerySurface,
    surfaceContainerHighest = StationerySurface,
    onSurfaceVariant = StationeryMuted,
    outline = StationeryMuted,
    outlineVariant = StationeryLine,
)

private val DarkScheme = darkColorScheme(
    primary = DarkroomInk,
    onPrimary = DarkroomBackground,
    secondaryContainer = DarkroomLine,
    onSecondaryContainer = DarkroomInk,
    background = DarkroomBackground,
    onBackground = DarkroomInk,
    surface = DarkroomSurface,
    onSurface = DarkroomInk,
    surfaceContainerLow = DarkroomSurface,
    surfaceContainer = DarkroomSurface,
    surfaceContainerHigh = DarkroomSurface,
    surfaceContainerHighest = DarkroomSurface,
    onSurfaceVariant = DarkroomMuted,
    outline = DarkroomMuted,
    outlineVariant = DarkroomLine,
)

private val GridShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

object GridTheme {
    val colors: GridColors
        @Composable get() = LocalGridColors.current
}

@Composable
fun GridTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val gridColors = if (darkTheme) DarkGridColors else LightGridColors
    CompositionLocalProvider(LocalGridColors provides gridColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = rememberGridTypography(),
            shapes = GridShapes,
        ) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                // Without a Surface, text/icons default to black: make them follow the theme.
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { content() }
            }
        }
    }
}
