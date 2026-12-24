package com.nbansal.grid.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nbansal.grid.sheet.MAX_COPIES
import com.nbansal.grid.sheet.Scope
import com.nbansal.grid.sheet.SheetState
import com.nbansal.grid.sheet.SheetViewModel
import com.nbansal.grid.sheet.freeSpots
import com.nbansal.grid.ui.theme.GridTheme

@Composable
private fun CopiesRow(title: String, subtitle: String, value: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = GridTheme.colors.muted)
        }
        Stepper(value, 1..MAX_COPIES, "copies", onChange = onChange)
    }
}

/** How many times each card in [scope] is printed. */
@Composable
fun CopiesSheet(vm: SheetViewModel, scope: Scope, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val cards by vm.cards.collectAsStateWithLifecycle()
    val value = SheetState(cards).targets(scope).firstOrNull()?.copies ?: 1
    SheetPanel("Copies", "Changes ${scopeLabel(scope, cards)}", onDismiss, modifier) {
        CopiesRow("Copies of each", "One for each of you", value) { vm.setCopies(scope, it) }
    }
}

/** Fills the free spots of the last page with repeats: each tap on a card adds one copy of it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RepeatSheet(vm: SheetViewModel, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val cards by vm.cards.collectAsStateWithLifecycle()
    val style by vm.style.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val left = freeSpots(cards)
    val subtitle = when (left) {
        0 -> "No free spots left"
        1 -> "1 free spot left"
        else -> "$left free spots left"
    }
    SheetPanel("Repeat favourites", subtitle, onDismiss, modifier) {
        FlowRow(
            Modifier.fillMaxWidth().heightIn(max = windowFraction(0.36f)).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            cards.forEachIndexed { i, card ->
                val thumb by produceState<ImageBitmap?>(null, card.copy(copies = 1), style, filter) {
                    value = vm.cardThumbnail(card.copy(copies = 1), style, filter).asImageBitmap()
                }
                val t = card.template
                val w = minOf(72f, 92f * t.cardWidthMm / t.cardHeightMm)
                Box(
                    Modifier.size(80.dp, 100.dp)
                        .clickable(enabled = left > 0, onClickLabel = "Add a copy") { vm.addCopy(setOf(card.id)) }
                        .semantics { contentDescription = "Card ${i + 1}, ${card.copies} of them" },
                ) {
                    thumb?.let {
                        Image(it, null, Modifier.align(Alignment.Center).size(w.dp, (w * t.cardHeightMm / t.cardWidthMm).dp).shadow(3.dp))
                    }
                    if (card.copies > 1) Text(
                        "×${card.copies}",
                        Modifier.align(Alignment.TopEnd).background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.large)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = GridTheme.colors.line)
        CopiesRow("Copies of every card", "One for each of you", cards.firstOrNull()?.copies ?: 1) { vm.setCopies(Scope.All, it) }
    }
}
