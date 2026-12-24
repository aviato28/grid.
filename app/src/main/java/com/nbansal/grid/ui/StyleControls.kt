package com.nbansal.grid.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.nbansal.grid.render.CaptionFonts
import com.nbansal.grid.sheet.Align
import com.nbansal.grid.sheet.CaptionFont
import com.nbansal.grid.sheet.CardStyle
import com.nbansal.grid.sheet.DateFormat
import com.nbansal.grid.sheet.FILM_STAMP_ARGB
import com.nbansal.grid.sheet.FooterLayout
import com.nbansal.grid.sheet.FrameColor
import com.nbansal.grid.sheet.TextColor
import com.nbansal.grid.sheet.TextSize
import com.nbansal.grid.ui.theme.GridTheme

@Composable
fun fontFamilyFor(font: CaptionFont): FontFamily {
    val context = LocalContext.current
    return remember(font) {
        val res = CaptionFonts.resId(font)
        if (res != null) FontFamily(Font(res)) else FontFamily(Font(CaptionFonts.CLEAN_ASSET, context.assets))
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text, style = MaterialTheme.typography.bodyMedium, color = GridTheme.colors.muted,
        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
    )
}

/** A label column with its options to the right. */
@Composable
private fun OptionRow(label: String, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(72.dp), style = MaterialTheme.typography.bodyMedium, color = GridTheme.colors.muted)
        Box(Modifier.weight(1f)) { content() }
    }
}

/** A pill option; ink ring when [selected]. */
@Composable
fun Chip(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val colors = GridTheme.colors
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 2.dp)
            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.onSurface else colors.line, CircleShape)
            .heightIn(min = 44.dp)
            .widthIn(min = 52.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun ChipText(text: String) = Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)

/** A colour swatch; a null [argb] is "Auto (shape default)", drawn as an "A". */
@Composable
private fun Dot(argb: Int?, selected: Boolean, label: String, onClick: () -> Unit) {
    val colors = GridTheme.colors
    Box(
        Modifier
            .size(48.dp)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(4.dp)
            .border(2.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
            .padding(4.dp)
            .background(argb?.let { Color(it) } ?: Color.Transparent, CircleShape)
            .border(1.dp, colors.line, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (argb == null) Text("A", style = MaterialTheme.typography.bodySmall) }
}

private fun fontLabel(f: CaptionFont) = when (f) {
    CaptionFont.Handwritten -> "Hand"
    CaptionFont.Pencil -> "Pen"
    CaptionFont.Typewriter -> "Type"
    else -> f.label
}

/** Tiny drawing of a footer layout. */
@Composable
private fun LayoutThumb(layout: FooterLayout?, selected: Boolean, onClick: () -> Unit) {
    val colors = GridTheme.colors
    val ink = MaterialTheme.colorScheme.onSurface
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(84.dp).selectable(selected, role = Role.RadioButton, onClick = onClick).padding(vertical = 4.dp),
    ) {
        Canvas(
            Modifier
                .size(48.dp, 60.dp)
                .border(if (selected) 2.dp else 1.dp, if (selected) ink else colors.line, MaterialTheme.shapes.extraSmall),
        ) {
            val w = size.width
            val h = size.height
            val photoH = h * 0.62f
            drawRect(colors.line, Offset(w * 0.1f, h * 0.08f), Size(w * 0.8f, photoH - h * 0.08f))
            fun bar(x: Float, y: Float, bw: Float, c: Color = ink) =
                drawRoundRect(c, Offset(w * x, h * y), Size(w * bw, h * 0.05f), CornerRadius(2f, 2f))
            val y1 = 0.74f
            when (layout) {
                null, FooterLayout.CaptionOnly -> bar(0.25f, 0.8f, 0.5f)
                FooterLayout.CaptionAndDate -> { bar(0.25f, y1, 0.5f); bar(0.33f, 0.86f, 0.34f, colors.muted) }
                FooterLayout.CaptionLeftDateRight -> { bar(0.1f, 0.8f, 0.42f); bar(0.66f, 0.8f, 0.24f, colors.muted) }
                FooterLayout.CaptionDateLocation -> { bar(0.25f, y1, 0.5f); bar(0.2f, 0.86f, 0.6f, colors.muted) }
                FooterLayout.DateOnly -> bar(0.3f, 0.8f, 0.4f, colors.muted)
                FooterLayout.LocationOnly -> bar(0.2f, 0.8f, 0.6f, colors.muted)
                FooterLayout.FilmStamp -> {
                    bar(0.25f, 0.8f, 0.5f)
                    drawRoundRect(Color(FILM_STAMP_ARGB), Offset(w * 0.52f, photoH - h * 0.1f), Size(w * 0.34f, h * 0.045f), CornerRadius(2f, 2f))
                }
                FooterLayout.Blank -> {}
            }
        }
        Text(
            layout?.label ?: "Auto", style = MaterialTheme.typography.bodySmall, color = if (selected) ink else colors.muted,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
        )
    }
}

typealias StyleChange = ((CardStyle) -> CardStyle) -> Unit

/** Font, colour, size and alignment. */
@Composable
fun TextControls(style: CardStyle, onChange: StyleChange) {
    OptionRow("Font") {
        val fonts = listOf(null) + CaptionFont.entries
        // Opens scrolled so the current font is on screen.
        val list = rememberLazyListState((fonts.indexOf(style.font) - 1).coerceAtLeast(0))
        LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(fonts) { f ->
                Chip(style.font == f, { onChange { it.copy(font = f) } }) {
                    if (f == null) ChipText("Auto")
                    else Text(fontLabel(f), style = TextStyle(fontFamily = fontFamilyFor(f), fontSize = 21.sp), maxLines = 1)
                }
            }
        }
    }
    OptionRow("Colour") {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            for (c in TextColor.entries) Dot(c.argb, style.textColor == c, c.label) { onChange { it.copy(textColor = c) } }
        }
    }
    OptionRow("Size") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (s in TextSize.entries) Chip(style.textSize == s, { onChange { it.copy(textSize = s) } }) {
                ChipText(when (s) { TextSize.S -> "Small"; TextSize.M -> "Medium"; TextSize.L -> "Large" })
            }
        }
    }
    OptionRow("Align") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (a in Align.entries) Chip(style.align == a, { onChange { it.copy(align = a) } }) {
                ChipText(when (a) { Align.Start -> "Left"; Align.Center -> "Centre"; Align.End -> "Right" })
            }
        }
    }
}

/** Frame colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FrameControls(style: CardStyle, onChange: StyleChange) {
    SectionLabel("Frame colour")
    FlowRow {
        Dot(null, style.frameColor == null, "Auto") { onChange { it.copy(frameColor = null) } }
        for (c in FrameColor.entries) Dot(c.argb, style.frameColor == c, c.label) { onChange { it.copy(frameColor = c) } }
    }
}

/** Footer layout and date format. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LayoutControls(style: CardStyle, onChange: StyleChange) {
    SectionLabel("Layout")
    FlowRow {
        for (l in listOf(null) + FooterLayout.entries) LayoutThumb(l, style.layout == l) { onChange { it.copy(layout = l) } }
    }
    SectionLabel("Date format")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (d in DateFormat.entries) Chip(style.dateFormat == d, { onChange { it.copy(dateFormat = d) } }) { ChipText(d.label) }
    }
}

/** All style controls in one column, for the card editor. */
@Composable
fun StyleControls(style: CardStyle, onChange: StyleChange) {
    TextControls(style, onChange)
    FrameControls(style, onChange)
    LayoutControls(style, onChange)
    Spacer(Modifier.height(16.dp))
}
