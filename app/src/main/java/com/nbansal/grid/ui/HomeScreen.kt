package com.nbansal.grid.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nbansal.grid.BuildConfig
import com.nbansal.grid.draft.Draft
import com.nbansal.grid.draft.dayAgo
import com.nbansal.grid.sheet.SheetViewModel
import com.nbansal.grid.sheet.expandCopies
import com.nbansal.grid.ui.theme.GridTheme
import kotlinx.coroutines.launch

/** The angle a sheet lies at on the desk; always the same for the same sheet. */
internal fun deskTilt(id: String): Float {
    val h = id.hashCode()
    val angle = 1.5f + Math.floorMod(h, 4) * 0.5f
    return if (Math.floorMod(h / 4, 2) == 0) angle else -angle
}

/** The desk: the latest sheet large, the others in two columns, and one + to start another. */
@Composable
fun HomeScreen(vm: SheetViewModel, checking: Boolean, onNewSheet: () -> Unit, onOpenDraft: (String) -> Unit, onCheckForUpdates: () -> Unit) {
    val colors = GridTheme.colors
    val drafts by vm.drafts.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refreshDrafts(); loaded = true }
    var renaming by remember { mutableStateOf<Draft?>(null) }
    var deleting by remember { mutableStateOf<Draft?>(null) }

    @Composable
    fun sheet(d: Draft, large: Boolean) = DeskSheet(
        vm, d, large, onOpen = { onOpenDraft(d.id) }, onRename = { renaming = d },
        onDuplicate = { scope.launch { vm.duplicateDraft(d.id) } }, onDelete = { deleting = d },
    )

    Box(Modifier.fillMaxSize().background(colors.desk)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Header(checking, onCheckForUpdates)
            // One snapshot for the whole grid: its content is read later, when the list may already be empty.
            val sheets = drafts
            if (sheets.isEmpty()) {
                if (loaded) EmptyDesk(Modifier.weight(1f))
            } else {
                val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyVerticalGrid(
                    GridCells.Fixed(2), Modifier.weight(1f).fillMaxWidth(),
                    // Room under the last sheet, so + never covers its name.
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 12.dp, bottom = FAB_SIZE + 40.dp + nav),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    val latest = sheets.first()
                    item(key = latest.id, span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Box(Modifier.widthIn(max = 214.dp)) { sheet(latest, large = true) }
                        }
                    }
                    items(sheets.drop(1), key = { it.id }) { sheet(it, large = false) }
                }
            }
        }
        Box(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp).size(FAB_SIZE)
                .shadow(8.dp, CircleShape).background(colors.accent, CircleShape).clip(CircleShape)
                .clickable(onClickLabel = "Pick photos", role = Role.Button, onClick = onNewSheet)
                .semantics { contentDescription = "New page" },
            contentAlignment = Alignment.Center,
        ) { Icon(GridIcons.Add, null, Modifier.size(34.dp), tint = colors.onAccent) }
    }
    renaming?.let { d ->
        NameDialog("Rename page", d.name, { renaming = null }) { n -> scope.launch { vm.renameDraft(d.id, n) }; renaming = null }
    }
    deleting?.let { d ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete “${d.name}”?") },
            text = { Text("This removes the page and the photos saved with it. It can’t be undone.") },
            confirmButton = { TextButton(onClick = { scope.launch { vm.deleteDraft(d.id) }; deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel", color = colors.muted) } },
        )
    }
}

private val FAB_SIZE = 72.dp

@Composable
private fun Header(checking: Boolean, onCheckForUpdates: () -> Unit) {
    val colors = GridTheme.colors
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 10.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            buildAnnotatedString {
                append("Grid")
                withStyle(SpanStyle(color = colors.accent)) { append(".") }
            },
            Modifier.weight(1f), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, fontSize = 34.sp,
        )
        Box {
            IconButton(onClick = { menu = true }) { Icon(GridIcons.More, "Menu") }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(
                    text = { Text(if (checking) "Checking…" else "Check for updates") },
                    enabled = !checking,
                    onClick = { menu = false; onCheckForUpdates() },
                )
                Text(
                    "Version ${BuildConfig.VERSION_NAME}", Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = colors.muted,
                )
            }
        }
    }
}

/** One saved sheet lying on the desk. Tap to open; long press or ⋮ to rename, duplicate or delete. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeskSheet(
    vm: SheetViewModel, d: Draft, large: Boolean, onOpen: () -> Unit, onRename: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit,
) {
    val colors = GridTheme.colors
    val thumb by produceState<ImageBitmap?>(null, d.id, d.updatedAt, large) {
        value = vm.draftThumbnail(d, if (large) 3.2f else 2.4f)?.asImageBitmap()
    }
    var menu by remember { mutableStateOf(false) }
    val printed = expandCopies(d.cards).size
    Box {
        Column(
            Modifier.fillMaxWidth().combinedClickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                onClickLabel = "Open", onLongClickLabel = "Rename, duplicate or delete",
                onLongClick = { menu = true }, onClick = onOpen,
            ),
        ) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(vm.paper.widthMm / vm.paper.heightMm)
                    .graphicsLayer { rotationZ = if (large) -2f else deskTilt(d.id) }
                    .shadow(if (large) 14.dp else 8.dp).background(Color.White),
            ) {
                thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
            }
            Column(Modifier.fillMaxWidth().padding(top = if (large) 18.dp else 12.dp, end = 36.dp)) {
                Text(d.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "$printed ${if (printed == 1) "card" else "cards"} · ${dayAgo(System.currentTimeMillis(), d.updatedAt)}",
                    style = MaterialTheme.typography.bodySmall, color = colors.muted, maxLines = 2,
                )
            }
        }
        Box(Modifier.align(Alignment.BottomEnd)) {
            IconButton(onClick = { menu = true }) { Icon(GridIcons.More, "More options for ${d.name}", tint = colors.muted) }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
                DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; onDuplicate() })
                DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

/** A blank page waiting on the desk, and an arrow down to the +. */
@Composable
private fun EmptyDesk(modifier: Modifier) {
    val muted = GridTheme.colors.muted
    Column(modifier.fillMaxWidth().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(32.dp))
        Box(
            Modifier.width(230.dp).aspectRatio(210f / 297f).graphicsLayer { rotationZ = -3f }
                .shadow(12.dp).background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "Pick a few photos to make your first page", Modifier.padding(28.dp),
                style = MaterialTheme.typography.titleMedium, color = Color(0xFF141414), textAlign = TextAlign.Center,
            )
        }
        // Takes what is left, so the arrow always ends just above the + in the corner.
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val end = Offset(size.width - 56.dp.toPx(), size.height - FAB_SIZE.toPx() - 36.dp.toPx())
            val start = Offset(size.width / 2, 28.dp.toPx())
            if (end.y - start.y < 32.dp.toPx()) return@Canvas // a short screen: no room for it
            val line = Path().apply {
                moveTo(start.x, start.y)
                quadraticTo(start.x, (start.y + end.y) / 2, (start.x + end.x) / 2, (start.y + end.y) / 2)
                quadraticTo(end.x, (start.y + end.y) / 2, end.x, end.y)
            }
            val width = 2.dp.toPx()
            drawPath(
                line, muted,
                style = Stroke(width, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 7.dp.toPx()))),
            )
            val a = 10.dp.toPx()
            drawLine(muted, end, end + Offset(-a * 0.7f, -a), width, StrokeCap.Round)
            drawLine(muted, end, end + Offset(a * 0.7f, -a), width, StrokeCap.Round)
        }
    }
}
