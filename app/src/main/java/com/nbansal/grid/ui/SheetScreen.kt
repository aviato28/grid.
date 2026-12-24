package com.nbansal.grid.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nbansal.grid.sheet.Scope
import com.nbansal.grid.sheet.SheetViewModel
import com.nbansal.grid.sheet.expandCopies
import com.nbansal.grid.sheet.packCards
import com.nbansal.grid.ui.theme.GridTheme

private enum class Panel { None, FineTune, Shape, Copies, Repeat }

/** The page: pages of cards, the looks, and the tools. */
@Composable
fun SheetScreen(vm: SheetViewModel, onBack: () -> Unit, onEdit: (Int) -> Unit, onPrint: () -> Unit) {
    val colors = GridTheme.colors
    val cards by vm.cards.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val selecting by vm.selecting.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val openId by vm.openId.collectAsStateWithLifecycle()
    val sheetStyle by vm.style.collectAsStateWithLifecycle()
    val sheetFilter by vm.filter.collectAsStateWithLifecycle()
    val name by vm.name.collectAsStateWithLifecycle()
    val canUndo by vm.canUndo.collectAsStateWithLifecycle()
    val canRedo by vm.canRedo.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf(false) }
    var panel by rememberSaveable { mutableStateOf(Panel.None) }
    val shapes = cards.map { it.templateId to it.copies }
    val pages = remember(shapes) { packCards(cards) }
    val printed = remember(shapes) { expandCopies(cards).size }
    val scope = Scope.of(selection)
    val pickMore = rememberPhotoPicker { vm.addPhotos(it) }
    val pagerState = rememberPagerState { pages.size }
    BackHandler(enabled = selecting) { vm.stopSelecting() }
    // Restored after process death: wait for the draft, or leave if it is gone.
    if (loading || openId == null) {
        if (!loading) LaunchedEffect(Unit) { onBack() }
        LoadingBox()
        return
    }
    // Fine-tune and Shape shrink the page into the space above them.
    val focused = panel == Panel.FineTune || panel == Panel.Shape
    val nothingPicked = selecting && selection.isEmpty()
    val close = { panel = Panel.None }

    Box(Modifier.fillMaxSize().background(if (focused) colors.desk else MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.statusBarsPadding())
            if (!focused) {
                if (selecting) SelectionTopBar(selection.size, canUndo, vm)
                else Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(GridIcons.Back, "Back") }
                    Column(Modifier.weight(1f).clickable(onClickLabel = "Rename") { renaming = true }.padding(4.dp)) {
                        Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "$printed ${if (printed == 1) "card" else "cards"} · ${pages.size} ${if (pages.size == 1) "page" else "pages"}",
                            style = MaterialTheme.typography.bodySmall, color = colors.muted, maxLines = 1,
                        )
                    }
                    if (canUndo) IconButton(onClick = vm::undo) { Icon(GridIcons.Undo, "Undo") }
                    if (canRedo) IconButton(onClick = vm::redo) { Icon(GridIcons.Redo, "Redo") }
                    TextButton(onClick = { vm.startSelecting() }, enabled = cards.isNotEmpty()) { Text("Select") }
                }
            }
            if (pages.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No photos yet. Add some to start.", color = colors.muted)
                }
            } else {
                PagesView(
                    vm, pages, cards, sheetStyle, sheetFilter, selection, pagerState,
                    Modifier.weight(1f).fillMaxWidth().padding(vertical = if (focused) 8.dp else 0.dp),
                    enabled = !focused,
                    onTap = { i -> if (selecting) vm.toggleSelect(cards[i].id) else onEdit(i) },
                    onLongPress = { i -> vm.toggleSelect(cards[i].id) },
                    onMove = vm::move,
                    onFreeSpot = pickMore,
                )
            }
            if (!focused) {
                PageIndicator(pagerState.currentPage, pages.size)
                val free = pages.lastOrNull()?.free?.size ?: 0
                if (free > 0 && !selecting) FreeRow(free, pickMore) { panel = Panel.Repeat }
                if (cards.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Looks", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                        Text(
                            if (nothingPicked) "Tap cards to select them" else "Changes ${scopeLabel(scope, cards)}",
                            style = MaterialTheme.typography.bodySmall, color = colors.muted,
                        )
                    }
                    LooksRow(vm, scope, Modifier.fillMaxWidth(), enabled = !nothingPicked)
                }
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (selecting) Arrangement.SpaceEvenly else Arrangement.Start,
                ) {
                    if (selecting) {
                        val some = selection.isNotEmpty()
                        Tool(GridIcons.Shape, "Shape", some) { panel = Panel.Shape }
                        Tool(GridIcons.Tune, "Fine-tune", some) { panel = Panel.FineTune }
                        Tool(GridIcons.Copies, "Copies", some) { panel = Panel.Copies }
                        Tool(GridIcons.Duplicate, "Duplicate", some) { vm.duplicateSelected() }
                        Tool(GridIcons.Remove, "Remove", some) { vm.removeSelected() }
                    } else {
                        Tool(GridIcons.Add, "Add", true, pickMore)
                        Tool(GridIcons.Shape, "Shape", cards.isNotEmpty()) { panel = Panel.Shape }
                        Tool(GridIcons.Tune, "Fine-tune", cards.isNotEmpty()) { panel = Panel.FineTune }
                        Button(
                            onClick = onPrint,
                            enabled = cards.isNotEmpty(),
                            modifier = Modifier.weight(1f).padding(start = 8.dp, end = 8.dp).heightIn(min = 52.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        ) { Text("Print", fontSize = 17.sp, fontWeight = FontWeight.Medium) }
                    }
                }
            }
            when (panel) {
                Panel.FineTune -> FineTuneSheet(vm, scope, close)
                Panel.Shape -> ShapeSheet(vm, scope, close)
                else -> {}
            }
        }
        if (panel == Panel.Copies || panel == Panel.Repeat) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)).pointerInput(Unit) { detectTapGestures { close() } })
            val bottom = Modifier.align(Alignment.BottomCenter)
            if (panel == Panel.Copies) CopiesSheet(vm, scope, close, bottom) else RepeatSheet(vm, close, bottom)
        }
    }
    if (renaming) NameDialog("Rename sheet", name, { renaming = false }) { vm.setName(it); renaming = false }
    ExportSheet(vm)
}

@Composable
private fun SelectionTopBar(count: Int, canUndo: Boolean, vm: SheetViewModel) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = vm::stopSelecting) { Icon(GridIcons.Close, "Stop selecting") }
        Text(
            "$count ${if (count == 1) "card" else "cards"} selected", Modifier.weight(1f).padding(4.dp),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 1,
        )
        if (canUndo) IconButton(onClick = vm::undo) { Icon(GridIcons.Undo, "Undo") }
        TextButton(onClick = vm::selectAll) { Text("All") }
    }
}

/** Dots for a few pages, "3 / 12" for many, nothing for one. */
@Composable
private fun PageIndicator(current: Int, count: Int) {
    if (count < 2) return
    val colors = GridTheme.colors
    Box(Modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.Center) {
        if (count > 8) Text("${current + 1} / $count", style = MaterialTheme.typography.bodySmall, color = colors.muted)
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(count) { i ->
                Box(Modifier.size(6.dp).background(if (i == current) MaterialTheme.colorScheme.onBackground else colors.line, CircleShape))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FreeRow(free: Int, onAdd: () -> Unit, onRepeat: () -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Text(
            if (free == 1) "1 free spot" else "$free free spots",
            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = GridTheme.colors.muted,
        )
        TextButton(onClick = onAdd) { Text("Add photos") }
        Text("·", color = GridTheme.colors.muted)
        TextButton(onClick = onRepeat) { Text("Repeat favourites") }
    }
}

/** An icon over its name. */
@Composable
private fun Tool(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.widthIn(min = 64.dp).heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null)
        Text(label, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}
