package com.nbansal.grid.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The app's thin-line icons: stroke 1.8 on a 24 viewport, tinted by the caller. */
object GridIcons {
    private fun icon(name: String, path: String, mirror: Boolean = false, width: Float = 1.8f): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror)
            .addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                stroke = SolidColor(Color.Black), strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
            .build()

    val Back = icon("Back", "M15 5 L8 12 L15 19", mirror = true)
    val Close = icon("Close", "M6 6 L18 18 M18 6 L6 18")
    val Undo = icon("Undo", "M9 5 L4 10 L9 15 M4 10 H14.5 a5 5 0 0 1 0 10 H11", mirror = true)
    val Redo = icon("Redo", "M15 5 L20 10 L15 15 M20 10 H9.5 a5 5 0 0 0 0 10 H13", mirror = true)
    val Add = icon("Add", "M12 5 V19 M5 12 H19")
    val Minus = icon("Minus", "M5 12 H19")
    val Shape = icon("Shape", "M4 4 H11 V15 H4 Z M14 9 H20 V20 H14 Z")
    val Tune = icon("Tune", "M4 7 H13 M17 7 H20 M15 5 V9 M4 17 H7 M11 17 H20 M9 15 V19")
    val Copies = icon("Copies", "M9 9 H20 V20 H9 Z M15 9 V4 H4 V15 H9")
    val Duplicate = icon("Duplicate", "M9 9 H20 V20 H9 Z M15 9 V4 H4 V15 H9 M14.5 12 V17 M12 14.5 H17")
    val Remove = icon("Remove", "M5 7 H19 M10 7 V4.5 H14 V7 M7 7 L8 20 H16 L17 7 M10.5 11 V16 M13.5 11 V16")
    val Replace = icon("Replace", "M5 8 H19 M15 4 L19 8 L15 12 M19 16 H5 M9 12 L5 16 L9 20")
    val Share = icon("Share", "M12 15 V4 M8 8 L12 4 L16 8 M5 13 V20 H19 V13")
    val Calendar = icon("Calendar", "M5 6 H19 V20 H5 Z M5 10.5 H19 M9 4 V7.5 M15 4 V7.5")
    val Pin = icon("Pin", "M12 21 C8 16.5 6 13.5 6 10 a6 6 0 0 1 12 0 C18 13.5 16 16.5 12 21 Z M12 8 V11.5")
    val More = icon("More", "M12 5.5 V5.6 M12 12 V12.1 M12 18.5 V18.6")
    val Check = icon("Check", "M5 12.5 L10 17.5 L19 7")
    val More = icon("More", "M12 5.5 v0.01 M12 12 v0.01 M12 18.5 v0.01", width = 3f)
    val Share = icon("Share", "M12 15 V4 M8 8 L12 4 L16 8 M7 11 H5 V20 H19 V11 H17")
    val Download = icon("Download", "M12 4 V15 M8 11 L12 15 L16 11 M5 20 H19")
}
