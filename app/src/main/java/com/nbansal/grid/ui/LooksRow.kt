package com.nbansal.grid.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nbansal.grid.sheet.Card
import com.nbansal.grid.sheet.Look
import com.nbansal.grid.sheet.Scope
import com.nbansal.grid.sheet.SheetState
import com.nbansal.grid.sheet.SheetViewModel
import com.nbansal.grid.ui.theme.GridTheme

/**
 * The looks as mini cards showing the sheet's first photo. Tapping one applies it to [scope]; the one every
 * card in scope wears has an ink ring; long press deletes a custom look.
 */
@Composable
fun LooksRow(vm: SheetViewModel, scope: Scope, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val cards by vm.cards.collectAsStateWithLifecycle()
    val style by vm.style.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val looks by vm.looks.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<Look?>(null) }
    val haptic = LocalHapticFeedback.current
    val sample = vm.lookSample(cards, scope)
    val match = SheetState(cards, style, filter).matchingLook(scope, looks)?.id
    LazyRow(
        modifier.alpha(if (enabled) 1f else 0.4f),
        contentPadding = PaddingValues(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        items(looks, key = { it.id }) { look ->
            LookThumb(
                vm, sample, look, selected = enabled && look.id == match, enabled = enabled,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    vm.applyLook(scope, look)
                },
                onLongClick = if (look.custom) ({ deleting = look }) else null,
            )
        }
    }
    deleting?.let { look ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete “${look.name}”?") },
            text = { Text("Cards already wearing it stay as they are.") },
            confirmButton = { TextButton(onClick = { vm.deleteLook(look.id); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel", color = GridTheme.colors.muted) } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LookThumb(
    vm: SheetViewModel, sample: Card, look: Look, selected: Boolean, enabled: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)?,
) {
    val colors = GridTheme.colors
    val ink = MaterialTheme.colorScheme.onBackground
    val widthPx = with(LocalDensity.current) { 54.dp.roundToPx() }
    val thumb by produceState<ImageBitmap?>(null, sample, look, widthPx) {
        value = vm.lookThumbnail(sample, look, widthPx).asImageBitmap()
    }
    Column(
        Modifier.widthIn(min = 70.dp, max = 96.dp)
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Delete look")
            .semantics { this.selected = selected }
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(62.dp, 86.dp)
                .border(2.dp, if (selected) ink else Color.Transparent, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(54.dp, 78.dp).shadow(3.dp).background(Color.White)) {
                thumb?.let { Image(it, null, Modifier.size(54.dp, 78.dp), contentScale = ContentScale.FillBounds) }
            }
        }
        Text(
            look.name, Modifier.padding(start = 2.dp, end = 2.dp, top = 2.dp), style = MaterialTheme.typography.bodySmall,
            color = if (selected) ink else colors.muted, fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
