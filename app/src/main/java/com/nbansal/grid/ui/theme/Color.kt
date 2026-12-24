package com.nbansal.grid.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Extra tokens that Material3's ColorScheme has no slot for. Material's "primary" is ink: the accent is used
 * explicitly, on one thing per screen.
 */
@Immutable
data class GridColors(
    val muted: Color,
    val line: Color,
    val accent: Color,
    /** Text and icons on the accent. */
    val onAccent: Color,
    /** Behind sheets and Home. */
    val desk: Color,
)

// Stationery (light)
val StationeryBackground = Color(0xFFF4F1EA)
val StationeryDesk = Color(0xFFE9E4D9)
val StationerySurface = Color(0xFFFFFFFF)
val StationeryInk = Color(0xFF141414)
val StationeryMuted = Color(0xFF6D685D)
val StationeryLine = Color(0xFFD3CFC7)
val StationeryAccent = Color(0xFFFF5A1F)

// Darkroom (dark)
val DarkroomBackground = Color(0xFF161514)
val DarkroomDesk = Color(0xFF100F0E)
val DarkroomSurface = Color(0xFF22201E)
val DarkroomInk = Color(0xFFEDE8E0)
val DarkroomMuted = Color(0xFFA39C90)
val DarkroomLine = Color(0xFF3A3632)
val DarkroomAccent = Color(0xFFE5483B)
