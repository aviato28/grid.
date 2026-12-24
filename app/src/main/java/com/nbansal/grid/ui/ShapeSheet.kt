package com.nbansal.grid.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nbansal.grid.layout.CardTemplate
import com.nbansal.grid.sheet.Card
import com.nbansal.grid.sheet.Scope
import com.nbansal.grid.sheet.SheetState
import com.nbansal.grid.sheet.SheetViewModel
import com.nbansal.grid.sheet.Slot
import com.nbansal.grid.sheet.commonTemplate
import com.nbansal.grid.ui.theme.GridTheme
import com.nbansal.grid.ui.theme.MonoLabel

/** The five shapes offered up front; the rest sit under "More shapes". */
private val TOP_SHAPES = listOf(CardTemplate.Mini, CardTemplate.Classic, CardTemplate.Square, CardTemplate.PhotoStrip, CardTemplate.Ticket)

/** dp per mm for the up-front shapes, so their relative sizes show. */
private const val SHAPE_SCALE = 0.95f

/** Picks the card shape for [scope], previewed with the sheet's own photos. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShapeSheet(vm: SheetViewModel, scope: Scope, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val cards by vm.cards.collectAsStateWithLifecycle()
    val sheetStyle by vm.style.collectAsStateWithLifecycle()
    val sheetFilter by vm.filter.collectAsStateWithLifecycle()
    var more by rememberSaveable { mutableStateOf(false) }
    val state = SheetState(cards, sheetStyle, sheetFilter)
    val targets = state.targets(scope)
    val current = commonTemplate(targets)?.id
    val style = state.effectiveStyle(scope)
    val filter = state.effectiveFilter(scope)
    // The user's photos, used in turn so the shapes do not all show the same one.
    val photos = (targets + cards).flatMap { it.filledSlots }.distinctBy { it.uri }
    val text = targets.firstOrNull()

    fun sample(t: CardTemplate, at: Int) = Card(
        id = 0, templateId = t.id,
        slots = List(t.windowCount) { photos.getOrNull((at + it) % photos.size.coerceAtLeast(1)) ?: Slot() },
        caption = text?.caption?.take(t.captionMax)?.ifBlank { null } ?: "hello",
        date = text?.date, location = text?.location.orEmpty(),
        showDate = text?.showDate == true, showPlace = text?.showPlace == true,
    )

    @Composable
    fun option(t: CardTemplate, at: Int, width: Dp, box: Dp, scale: Float) {
        val selected = current == t.id
        val colors = GridTheme.colors
        val w = (t.cardWidthMm * scale).dp
        val h = (t.cardHeightMm * scale).dp
        val px = with(LocalDensity.current) { maxOf(w, h).roundToPx() }
        val card = sample(t, at)
        val thumb by produceState<ImageBitmap?>(null, card, style, filter, px) {
            value = vm.cardThumbnail(card, style, filter, px).asImageBitmap()
        }
        Column(
            Modifier.width(width).selectable(selected, role = Role.RadioButton) { vm.applyShape(t.id, scope); onDismiss() }
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.height(box), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.border(2.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent).padding(5.dp),
                ) {
                    Box(Modifier.size(w, h).shadow(4.dp)) {
                        thumb?.let { Image(it, null, Modifier.size(w, h)) }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(t.displayName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(t.sizeLabel, style = MonoLabel, color = colors.muted, maxLines = 1)
        }
    }

    SheetPanel("Shape", "Changes ${scopeLabel(scope, cards)}", onDismiss, modifier.height(windowFraction(0.62f))) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TOP_SHAPES.take(3).forEachIndexed { i, t -> option(t, i, 112.dp, 114.dp, SHAPE_SCALE) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                TOP_SHAPES.drop(3).forEachIndexed { i, t -> option(t, i + 3, if (i == 0) 112.dp else 160.dp, 156.dp, SHAPE_SCALE) }
            }
            if (more) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, maxItemsInEachRow = 3) {
                CardTemplate.All.filter { it !in TOP_SHAPES }.forEachIndexed { i, t ->
                    option(t, i, 112.dp, 108.dp, 96f / maxOf(t.cardWidthMm, t.cardHeightMm))
                }
            }
        }
        PillButton(
            if (more) "Fewer shapes" else "More shapes",
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
        ) { more = !more }
    }
}
