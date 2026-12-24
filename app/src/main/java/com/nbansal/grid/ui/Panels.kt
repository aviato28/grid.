package com.nbansal.grid.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nbansal.grid.sheet.Card
import com.nbansal.grid.sheet.Scope
import com.nbansal.grid.sheet.expandCopies
import com.nbansal.grid.ui.theme.GridTheme

/** "all 9 cards", "this card", "3 selected cards". */
fun scopeLabel(scope: Scope, cards: List<Card>): String = when (scope) {
    Scope.All -> expandCopies(cards).size.let { if (it == 1) "1 card" else "all $it cards" }
    is Scope.Cards -> if (scope.ids.size == 1) "this card" else "${scope.ids.size} selected cards"
}

/** [fraction] of the window's height, for panels that leave the page visible above them. */
@Composable
fun windowFraction(fraction: Float): Dp =
    with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height * fraction).toDp() }

/**
 * A bottom sheet drawn inside the screen (no window, no scrim), so whatever sits above stays visible and
 * usable. The host places it at the bottom; back and the close button call [onClose].
 */
@Composable
fun SheetPanel(title: String, subtitle: String, onClose: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onClose)
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 16.dp,
    ) {
        // Swallows stray taps so they never reach what is behind the panel.
        Column(Modifier.pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = GridTheme.colors.muted)
                }
                IconButton(onClick = onClose) { Icon(GridIcons.Close, "Close") }
            }
            content()
        }
    }
}

/** An outlined pill, or a solid ink one when [filled]. */
@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, filled: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        shape = CircleShape,
        color = if (filled) colors.primary else Color.Transparent,
        contentColor = if (filled) colors.onPrimary else colors.onSurface,
        border = if (filled) null else androidx.compose.foundation.BorderStroke(1.dp, GridTheme.colors.line),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

/** − n + in a pill. [label] names what is counted, for screen readers. */
@Composable
fun Stepper(value: Int, range: IntRange, label: String, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val colors = GridTheme.colors
    Row(modifier.border(1.dp, colors.line, CircleShape), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(value - 1) }, enabled = value > range.first) { Icon(GridIcons.Minus, "Fewer $label") }
        Text("$value", Modifier.widthIn(min = 32.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { onChange(value + 1) }, enabled = value < range.last) { Icon(GridIcons.Add, "More $label") }
    }
}
