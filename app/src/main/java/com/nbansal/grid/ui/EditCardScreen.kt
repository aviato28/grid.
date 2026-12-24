package com.nbansal.grid.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nbansal.grid.layout.CardField
import com.nbansal.grid.layout.CardTemplate
import com.nbansal.grid.layout.Decoration
import com.nbansal.grid.layout.PanZoom
import com.nbansal.grid.render.CaptionFonts
import com.nbansal.grid.sheet.Align
import com.nbansal.grid.sheet.Card
import com.nbansal.grid.sheet.CardStyle
import com.nbansal.grid.sheet.FooterLayout
import com.nbansal.grid.sheet.MAX_LABEL
import com.nbansal.grid.sheet.MAX_STAT_NAME
import com.nbansal.grid.sheet.Scope
import com.nbansal.grid.sheet.SheetViewModel
import com.nbansal.grid.sheet.Stat
import com.nbansal.grid.sheet.TextMeasurer
import com.nbansal.grid.sheet.TextRole
import com.nbansal.grid.sheet.TextRun
import com.nbansal.grid.sheet.effectiveTextColor
import com.nbansal.grid.sheet.layoutFooter
import com.nbansal.grid.ui.theme.GridTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

private enum class EditPanel { None, Look, FineTune, Copies }

/** Space either side of the card's pager page, so the neighbours peek in. */
private val PEEK = 44.dp
private val CARD_GAP = 40.dp

/** Holds a line open for a caption that is still empty (not whitespace, so it is not trimmed away). */
private const val EMPTY_LINE = "\u200B"

/**
 * One card at a time, edited where it is: type on it, pinch its photos, swipe to the next. Every change goes
 * straight to the view model. [onLastRemoved] is told when Remove took the only card (the editor closes).
 */
@Composable
fun EditCardScreen(vm: SheetViewModel, index: Int, onLastRemoved: () -> Unit = {}, onClose: () -> Unit) {
    val colors = GridTheme.colors
    // Immediate, so a text field sees its own keystroke before the next one arrives.
    val cards by vm.cards.collectAsStateWithLifecycle(context = Dispatchers.Main.immediate)
    val loading by vm.loading.collectAsStateWithLifecycle()
    val openId by vm.openId.collectAsStateWithLifecycle()
    val sheetStyle by vm.style.collectAsStateWithLifecycle(context = Dispatchers.Main.immediate)
    val sheetFilter by vm.filter.collectAsStateWithLifecycle()
    val canUndo by vm.canUndo.collectAsStateWithLifecycle()
    var closed by remember { mutableStateOf(false) }
    // Once only: a second pop would leave the page too.
    val close = { if (!closed) { closed = true; onClose() } }
    if (loading) return LoadingBox()
    if (cards.isEmpty() || openId == null) {
        LaunchedEffect(Unit) { close() }
        return
    }

    // Keyed by card id, so undo and remove keep showing the same card.
    val pager = rememberPagerState(index.coerceIn(0, cards.lastIndex)) { cards.size }
    val page = pager.currentPage.coerceIn(0, cards.lastIndex)
    val card = cards[page]
    val id = card.id
    val tpl = card.template
    val scope = Scope.Cards(setOf(id))

    var panel by rememberSaveable { mutableStateOf(EditPanel.None) }
    // The window last touched, and whether it is being cropped; both belong to [slotCard].
    var slotCard by rememberSaveable { mutableLongStateOf(-1L) }
    var slot by rememberSaveable { mutableIntStateOf(0) }
    var cropOn by rememberSaveable { mutableStateOf(false) }
    val activeSlot = if (slotCard == id) slot.coerceIn(0, card.slots.lastIndex) else 0
    val cropping = cropOn && slotCard == id && card.slots.getOrNull(activeSlot)?.uri != null
    fun pickSlot(i: Int, crop: Boolean) { slotCard = id; slot = i; cropOn = crop }
    val stopCrop = { cropOn = false }

    val focus = LocalFocusManager.current
    LaunchedEffect(id) { focus.clearFocus() }
    val pickPhoto = rememberSinglePhotoPicker { uri -> vm.replacePhoto(id, activeSlot, uri) }
    val coroutine = rememberCoroutineScope()
    val context = LocalContext.current
    var sharing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    // A snackbar "Undo" is only offered while the change it names is still the latest one.
    val snackbar = remember { SnackbarHostState() }
    var offered by remember { mutableStateOf<Any?>(null) }
    fun current() = Triple(vm.cards.value, vm.style.value, vm.filter.value)
    fun offerUndo(message: String, restored: () -> Unit = {}) {
        offered = current()
        coroutine.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar(message, "Undo", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                vm.undo()
                restored()
            }
        }
    }
    LaunchedEffect(cards, sheetStyle, sheetFilter) {
        if (offered != null && offered != current()) {
            offered = null
            snackbar.currentSnackbarData?.dismiss()
        }
    }

    val ime = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val panelOpen = panel == EditPanel.Look || panel == EditPanel.FineTune
    BackHandler(enabled = cropping) { stopCrop() }

    Box(Modifier.fillMaxSize().background(if (panelOpen) colors.desk else MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { close() }) { Icon(GridIcons.Back, "Back") }
                Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(
                        "Card ${page + 1} of ${cards.size}", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium, maxLines = 1,
                    )
                    Text("Changes only this card", style = MaterialTheme.typography.bodySmall, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (CardField.Caption in tpl.fields) Box {
                    IconButton(onClick = { menu = true }) { Icon(GridIcons.More, "More options") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Use this caption on all cards") },
                            enabled = cards.size > 1,
                            onClick = {
                                menu = false
                                val before = current()
                                vm.applyCaptionToAll(card)
                                if (current() != before) offerUndo("Caption added to all cards")
                            },
                        )
                    }
                }
                if (canUndo) IconButton(onClick = vm::undo) { Icon(GridIcons.Undo, "Undo") }
                if (!cropping) TextButton(onClick = { focus.clearFocus(); close() }) {
                    Text("Done", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Medium)
                }
            }

            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) { detectTapGestures { stopCrop(); focus.clearFocus() } },
            ) {
                val maxCardW = maxWidth - PEEK * 2 - CARD_GAP
                // Room kept under the card for the hint and fields; less when something else takes the space.
                val reserve = when {
                    panelOpen -> 0.dp
                    ime -> if (tpl.footer != null) 0.dp else 96.dp
                    else -> 184.dp
                }
                val room = maxOf(maxHeight - reserve - 28.dp, 120.dp)
                val target = minOf(maxCardW * (tpl.cardHeightMm / tpl.cardWidthMm), room)
                val cardArea by animateDpAsState(target, if (pager.isScrollInProgress) tween(200) else snap(), label = "cardArea")
                val scroll = rememberScrollState()
                Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
                    HorizontalPager(
                        pager,
                        Modifier.fillMaxWidth().height(cardArea + 28.dp),
                        contentPadding = PaddingValues(horizontal = PEEK),
                        userScrollEnabled = !cropping,
                        key = { cards.getOrNull(it)?.id ?: -1L - it },
                    ) { i ->
                        val c = cards.getOrNull(i) ?: return@HorizontalPager
                        val ratio = c.template.cardWidthMm / c.template.cardHeightMm
                        val w = minOf(cardArea * ratio, maxCardW)
                        val h = w / ratio
                        Box(
                            Modifier.fillMaxSize().graphicsLayer {
                                val off = (i - pager.currentPage) - pager.currentPageOffsetFraction
                                // Narrow shapes are drawn in, so they still peek without covering the one in the middle.
                                val other = cards.getOrNull(if (off > 0) i - 1 else i + 1)?.template
                                val otherW = other?.let { minOf(cardArea * (it.cardWidthMm / it.cardHeightMm), maxCardW) } ?: w
                                translationX = -off.coerceIn(-1f, 1f) * (maxCardW - (w + otherW) / 2).toPx()
                                alpha = 1f - 0.55f * off.absoluteValue.coerceAtMost(1f)
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            val isCurrent = i == page
                            EditableCard(
                                vm, c, ordinalOf(cards, i), sheetStyle, sheetFilter, w, h, isCurrent,
                                cropSlot = if (isCurrent && cropping) activeSlot else -1,
                                onSelect = { coroutine.launch { pager.animateScrollToPage(i) } },
                                onCrop = { s -> focus.clearFocus(); pickSlot(s, true) },
                                onEmpty = { s -> pickSlot(s, false); pickPhoto() },
                                onOutside = { stopCrop(); focus.clearFocus() },
                            )
                        }
                    }
                    if (!panelOpen) {
                        // One height in both states, so starting to crop does not move the fields under it.
                        Box(
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 52.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                hint(card),
                                // Still measured while cropping, in case large text makes it the taller of the two.
                                if (cropping) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier,
                                style = MaterialTheme.typography.bodySmall, color = colors.muted, textAlign = TextAlign.Center,
                            )
                            if (cropping) Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Pinch to zoom, drag to move.", Modifier.weight(1f, fill = false).padding(end = 12.dp),
                                    style = MaterialTheme.typography.bodySmall, color = colors.muted,
                                )
                                PillButton("Done", filled = true) { stopCrop() }
                            }
                        }
                        androidx.compose.runtime.key(id) { CardFields(vm, card, sheetStyle) }
                    }
                }
                // The caption typed on the card stays in view as the keyboard takes the space.
                LaunchedEffect(ime) { if (ime && tpl.footer != null) scroll.scrollTo(0) }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            }

            when (panel) {
                EditPanel.Look -> SheetPanel("Look", "Changes only this card", { panel = EditPanel.None }) {
                    LooksRow(vm, scope, Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    PillButton("Fine-tune", Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) { panel = EditPanel.FineTune }
                }
                EditPanel.FineTune -> FineTuneSheet(vm, scope, { panel = EditPanel.None })
                else -> if (!ime) Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    EditTool(GridIcons.Replace, "Replace") { stopCrop(); pickPhoto() }
                    EditTool(GridIcons.Tune, "Look") { stopCrop(); focus.clearFocus(); panel = EditPanel.Look }
                    EditTool(GridIcons.Copies, "Copies") { stopCrop(); focus.clearFocus(); panel = EditPanel.Copies }
                    EditTool(GridIcons.Share, "Share", enabled = !sharing && card.filledSlots.isNotEmpty()) {
                        sharing = true
                        coroutine.launch {
                            runCatching { shareCard(context, vm, card) }
                                .onFailure { Toast.makeText(context, "Could not share this card", Toast.LENGTH_SHORT).show() }
                            sharing = false
                        }
                    }
                    EditTool(GridIcons.Remove, "Remove") {
                        stopCrop()
                        val last = cards.size == 1
                        vm.remove(id)
                        if (last) onLastRemoved()
                        else offerUndo("Card removed") {
                            val back = vm.cards.value.indexOfFirst { it.id == id }
                            if (back >= 0) coroutine.launch { pager.scrollToPage(back) }
                        }
                    }
                }
            }
        }
        if (panel == EditPanel.Copies) {
            val dismiss = { panel = EditPanel.None }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)).pointerInput(Unit) { detectTapGestures { dismiss() } })
            CopiesSheet(vm, scope, dismiss, Modifier.align(Alignment.BottomCenter))
        }
    }
}

private fun ordinalOf(cards: List<Card>, i: Int): Int = 1 + (0 until i).count { cards[it].templateId == cards[i].templateId }

private fun hint(card: Card): String {
    val t = card.template
    val type = if (t.footer != null) "Type on the card. " else ""
    val empty = if (card.slots.size > 1 && card.slots.any { it.uri == null }) "Tap an empty window to add. " else ""
    return "$type${empty}Pinch to crop. Swipe for the next one."
}

private suspend fun shareCard(context: Context, vm: SheetViewModel, card: Card) {
    val file = vm.exportCardImage(card)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share card"))
}

@Composable
private fun EditTool(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground.copy(alpha = if (enabled) 1f else 0.4f)
    Column(
        Modifier.heightIn(min = 56.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = ink)
        Text(label, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = ink, maxLines = 1)
    }
}

// ---- The card ---------------------------------------------------------------------------------------------

/** The card as it prints, with its crop gestures and the caption field laid over its footer. */
@Composable
private fun EditableCard(
    vm: SheetViewModel, card: Card, ordinal: Int, sheetStyle: CardStyle, sheetFilter: com.nbansal.grid.filter.FilterSettings,
    width: Dp, height: Dp, current: Boolean, cropSlot: Int,
    onSelect: () -> Unit, onCrop: (Int) -> Unit, onEmpty: (Int) -> Unit, onOutside: () -> Unit,
) {
    val accent = GridTheme.colors.accent
    val tpl = card.template
    val filter = card.filterFor(sheetFilter)
    val uris = card.slots.map { it.uri }
    // One (filtered) bitmap per window; the previous ones stay while a slider drag recomputes.
    val bitmaps by produceState(emptyList<Bitmap?>(), uris, filter, card.id) {
        value = card.slots.indices.map { vm.photos.preview(card, it, filter) }
    }
    val latestBitmaps by rememberUpdatedState(bitmaps)
    val crop by rememberUpdatedState(cropSlot)
    val cropTo by rememberUpdatedState(onCrop)
    val empty by rememberUpdatedState(onEmpty)
    val outside by rememberUpdatedState(onOutside)
    var focused by remember(card.id) { mutableStateOf(false) }
    val density = LocalDensity.current
    val widthPx = with(density) { width.toPx() }
    val pxPerMm = widthPx / tpl.cardWidthMm
    val caption = rememberCaptionSpot(card, sheetStyle)
    // The renderer's line is what shows, unless it had to cut the text short while it is being typed.
    val ownText = focused && caption != null && caption.cut
    val drawn = if (caption != null && card.caption.isBlank() && focused || ownText) card.copy(caption = EMPTY_LINE) else card
    val corner = when (tpl.decoration) { Decoration.TradingCard -> 3.5f; Decoration.SlideMount -> 2.5f; else -> 0f }

    Box(
        Modifier.size(width, height)
            .shadow(8.dp, RoundedCornerShape(with(density) { (corner * pxPerMm).toDp() }), clip = false)
            .then(if (current) Modifier else Modifier.clickable(onClickLabel = "Show this card", onClick = onSelect)),
    ) {
        Canvas(
            Modifier.fillMaxSize().then(
                if (!current) Modifier else Modifier.pointerInput(card.id, tpl.id) {
                    awaitEachGesture {
                        val s = size.width / tpl.cardWidthMm
                        fun windowAt(p: Offset) = tpl.photoWindows.indexOfFirst { it.contains(p.x / s, p.y / s) }
                        fun filled(i: Int) = vm.cards.value.firstOrNull { it.id == card.id }?.slots?.getOrNull(i)?.uri != null
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val start = windowAt(down.position)
                        var moved = false
                        var pinched = false
                        var active = crop
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) {
                                // Taken here, so the tap does not also count as one beside the card.
                                if (!moved && !pinched && event.changes.none { it.isConsumed }) {
                                    event.changes.forEach { it.consume() }
                                    when {
                                        start < 0 -> outside()
                                        filled(start) -> cropTo(start)
                                        else -> empty(start)
                                    }
                                }
                                break
                            }
                            if (pressed.size >= 2 && !pinched) {
                                pinched = true
                                val w = windowAt(event.calculateCentroid()).takeIf { it >= 0 } ?: start
                                active = if (w >= 0 && filled(w)) w else -1
                                if (active >= 0) cropTo(active)
                            }
                            if (pressed.any { it.id == down.id && (it.position - down.position).getDistance() > viewConfiguration.touchSlop }) moved = true
                            if (active >= 0 && (pinched || (moved && start == active))) {
                                val sl = vm.cards.value.firstOrNull { it.id == card.id }?.slots?.getOrNull(active)
                                val b = latestBitmaps.getOrNull(active)
                                if (sl != null && b != null) {
                                    val c = event.calculateCentroid(useCurrent = false)
                                    val pan = event.calculatePan()
                                    if (c != Offset.Unspecified) {
                                        val r = PanZoom.transform(
                                            b.width.toFloat(), b.height.toFloat(), tpl.photoWindows[active],
                                            PanZoom.State(sl.zoom, sl.panX, sl.panY),
                                            c.x / s, c.y / s, pan.x / s, pan.y / s, event.calculateZoom(),
                                        )
                                        vm.setCrop(card.id, active, r.zoom, r.panX, r.panY)
                                    }
                                }
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                },
            ),
        ) {
            val s = size.width / tpl.cardWidthMm
            drawIntoCanvas { c ->
                val nc = c.nativeCanvas
                nc.save()
                nc.scale(s, s)
                vm.renderer.drawCard(nc, drawn, sheetStyle, bitmaps, ordinal)
                nc.restore()
            }
            tpl.photoWindows.getOrNull(cropSlot)?.let { win ->
                val line = 3.dp.toPx()
                drawRect(
                    accent, Offset(win.left * s - line / 2, win.top * s - line / 2),
                    Size(win.width * s + line, win.height * s + line), style = Stroke(line),
                )
            }
        }
        if (!current) return@Box
        // What the windows do, for accessibility services (and tests); touch is handled by the canvas.
        tpl.photoWindows.forEachIndexed { i, win ->
            val filled = card.slots.getOrNull(i)?.uri != null
            val name = if (tpl.windowCount > 1) "Photo ${i + 1}" else "Photo"
            Box(
                with(density) {
                    Modifier.offset((win.left * pxPerMm).toDp(), (win.top * pxPerMm).toDp())
                        .size((win.width * pxPerMm).toDp(), (win.height * pxPerMm).toDp())
                }.semantics {
                    contentDescription = if (filled) "$name, crop" else "$name, empty, add a photo"
                    onClick { if (filled) cropTo(i) else empty(i); true }
                },
            )
        }
        if (caption != null && cropSlot < 0) {
            CaptionOnCard(vm, card, caption, pxPerMm, focused, ownText) { focused = it }
        }
    }
}

/** Where the renderer puts the caption of a card with a footer. */
private class CaptionSpot(val run: TextRun, val color: Int, val font: com.nbansal.grid.sheet.CaptionFont, val cut: Boolean, val alone: Boolean)

/** Null when the shape or its layout shows no caption on the card. */
@Composable
private fun rememberCaptionSpot(card: Card, sheetStyle: CardStyle): CaptionSpot? {
    val footer = card.template.footer ?: return null
    val context = LocalContext.current
    val resolved = card.resolveStyle(sheetStyle)
    val paint = remember(resolved.font) {
        Paint().apply {
            isAntiAlias = true; isSubpixelText = true; isLinearText = true
            typeface = CaptionFonts.load(context, resolved.font)
        }
    }
    // Measured as SheetRenderer does: magnified, so advances are not rounded at mm sizes.
    val measurer = TextMeasurer { text, sizeMm -> paint.textSize = sizeMm * 100f; paint.measureText(text) / 100f }
    val (layout, content) = card.copy(caption = card.caption.ifBlank { EMPTY_LINE }).shown(resolved.style)
    val style = resolved.style.copy(layout = layout)
    val runs = layoutFooter(footer, style, content, measurer)
    val run = runs.firstOrNull { it.role == TextRole.Primary } ?: return null
    if (layout == FooterLayout.DateOnly || layout == FooterLayout.LocationOnly) return null
    val cut = card.caption.isNotBlank() && run.text != card.caption.trim()
    return CaptionSpot(run, effectiveTextColor(style, resolved.frameArgb), resolved.font, cut, runs.size == 1)
}

/**
 * A field over the printed caption line, in the same font and size. Its own letters are clear, so what shows is
 * exactly what prints; it adds the caret and the keyboard.
 */
@Composable
private fun CaptionOnCard(
    vm: SheetViewModel, card: Card, spot: CaptionSpot, pxPerMm: Float, focused: Boolean, ownText: Boolean, onFocus: (Boolean) -> Unit,
) {
    val footer = card.template.footer ?: return
    val density = LocalDensity.current
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    val family = fontFamilyFor(spot.font)
    val run = spot.run
    val ink = Color(spot.color)
    // Room beside the line, so a hair's difference in measuring never scrolls the field.
    val slack = 4f
    val leftMm: Float
    val widthMm: Float
    when (run.align) {
        Align.Center -> { leftMm = footer.left - slack; widthMm = footer.width + 2 * slack }
        Align.Start -> { leftMm = run.x; widthMm = (if (spot.alone) footer.width else maxOf(run.widthMm, footer.width * 0.4f)) + slack }
        Align.End -> { widthMm = footer.width + slack; leftMm = run.x - widthMm }
    }
    val measurer = rememberTextMeasurer()
    var sizePx = run.sizeMm * pxPerMm
    val base = TextStyle(
        fontFamily = family,
        textAlign = when (run.align) { Align.Start -> TextAlign.Left; Align.Center -> TextAlign.Center; Align.End -> TextAlign.Right },
    )
    if (ownText) {
        // The whole text has to be visible while typing, so it may go smaller than it prints.
        val w = measurer.measure(card.caption, base.copy(fontSize = with(density) { sizePx.toSp() }), softWrap = false).size.width
        sizePx *= minOf(1f, footer.width * pxPerMm / w.coerceAtLeast(1))
    }
    val style = base.copy(fontSize = with(density) { sizePx.toSp() }, color = if (ownText) ink else Color.Transparent)
    val ascent = remember(style, density) { measurer.measure("x", style).firstBaseline }
    with(density) {
        // The whole footer takes the tap.
        Box(
            Modifier.offset((footer.left * pxPerMm).toDp(), (footer.top * pxPerMm).toDp())
                .size((footer.width * pxPerMm).toDp(), (footer.height * pxPerMm).toDp())
                .pointerInput(Unit) { detectTapGestures { requester.requestFocus() } },
        )
        BasicTextField(
            value = card.caption,
            // Return is Done: a footer caption is one line.
            onValueChange = { v -> vm.setCaption(card.id, v.replace("\n", "")); if ('\n' in v) focus.clearFocus() },
            modifier = Modifier
                .offset { IntOffset((leftMm * pxPerMm).roundToInt(), (run.baseline * pxPerMm - ascent).roundToInt()) }
                .requiredWidth((widthMm * pxPerMm).toDp())
                .focusRequester(requester)
                .onFocusChanged { onFocus(it.isFocused) }
                .semantics { contentDescription = "Caption on the card" },
            textStyle = style,
            // Not singleLine: that lays the text out unbounded, which ignores the alignment.
            maxLines = 1,
            cursorBrush = SolidColor(GridTheme.colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            decorationBox = { field ->
                Box(propagateMinConstraints = true) {
                    if (card.caption.isEmpty() && !focused && spot.alone) {
                        Text("Add a caption", Modifier.fillMaxWidth(), style = style.copy(color = ink.copy(alpha = 0.45f)), maxLines = 1)
                    }
                    field()
                }
            },
        )
    }
}

// ---- Fields under the card --------------------------------------------------------------------------------

/** The fields the template uses that are not typed on the card itself. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardFields(vm: SheetViewModel, card: Card, sheetStyle: CardStyle) {
    val t = card.template
    val style = card.rawStyle(sheetStyle)
    val auto = style.layout == null
    val captionHidden = style.layout in listOf(FooterLayout.DateOnly, FooterLayout.LocationOnly, FooterLayout.Blank)
    var picking by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (CardField.Caption in t.fields && (t.footer == null || captionHidden)) {
            val long = t.captionMax > 40
            TypedField(
                label = when {
                    t.id == "postcard" -> "Note"
                    t.id == "bookmark" -> "Quote"
                    t.id == "ticket" -> "Title"
                    captionHidden -> "Caption (not in this layout)"
                    else -> "Caption"
                },
                value = card.caption,
                onValueChange = { vm.setCaption(card.id, if (long) it else it.replace("\n", "")) },
                singleLine = !long,
                supporting = if (long) "${card.caption.length}/${t.captionMax}" else null,
            )
        }
        if (CardField.Label in t.fields) {
            TypedField(
                label = "Label",
                value = card.label,
                onValueChange = { v -> vm.updateCard(card.id, "label:${card.id}") { it.copy(label = v.replace("\n", "").take(MAX_LABEL)) } },
                placeholder = t.labelHint.orEmpty(),
            )
        }
        if (CardField.Date in t.fields || CardField.Location in t.fields) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (CardField.Date in t.fields) {
                    // Under Auto a date stays off the card until it is picked or accepted here.
                    val date = card.date
                    val suggested = auto && date != null && !card.showDate
                    DateBox(
                        text = date?.let(style.dateFormat::format),
                        suggested = suggested,
                        onClick = { if (suggested) vm.setDate(card.id, date) else picking = true },
                        onClear = { vm.setDate(card.id, null) },
                        Modifier.weight(1f),
                    )
                }
                if (CardField.Location in t.fields) {
                    val suggested = auto && !card.showPlace && card.location.isNotBlank()
                    if (suggested) FieldBox(
                        "Place · tap to add", GridIcons.Pin,
                        Modifier.weight(1f).clickable(onClickLabel = "Add the place") { vm.setPlace(card.id, card.location) },
                    ) {
                        Text(card.location, color = GridTheme.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else TypedField(
                        label = "Place",
                        value = card.location,
                        onValueChange = { vm.setPlace(card.id, it.replace("\n", "")) },
                        modifier = Modifier.weight(1f),
                        icon = GridIcons.Pin,
                        placeholder = "Add a place",
                        onClear = if (card.location.isNotEmpty()) ({ vm.setPlace(card.id, null) }) else null,
                    )
                }
            }
        }
        if (CardField.Stats in t.fields) Stats(vm, card)
    }
    if (picking) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (card.date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { vm.setDate(card.id, Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel", color = GridTheme.colors.muted) } },
        ) { DatePicker(state) }
    }
}

@Composable
private fun DateBox(text: String?, suggested: Boolean, onClick: () -> Unit, onClear: () -> Unit, modifier: Modifier = Modifier) {
    val colors = GridTheme.colors
    val shown = text != null && !suggested
    FieldBox(
        if (suggested) "Date · tap to add" else "Date",
        GridIcons.Calendar.takeUnless { shown },
        modifier.clickable(onClickLabel = if (suggested) "Add the date" else "Pick a date", onClick = onClick),
        onClear = onClear.takeIf { shown },
        clearLabel = "Clear date",
    ) {
        Text(text ?: "Add a date", color = if (shown) MaterialTheme.colorScheme.onSurface else colors.muted, maxLines = 1)
    }
}

/** A labelled rounded box: [icon], a small label over [content], and a clear button. */
@Composable
private fun FieldBox(
    label: String, icon: ImageVector?, modifier: Modifier = Modifier, onClear: (() -> Unit)? = null, clearLabel: String = "Clear",
    content: @Composable () -> Unit,
) {
    val colors = GridTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, colors.line, shape).heightIn(min = 52.dp).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.padding(end = 10.dp).size(20.dp), tint = colors.muted)
        Column(Modifier.weight(1f).padding(vertical = 6.dp).padding(end = if (onClear == null) 10.dp else 0.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            content()
        }
        if (onClear != null) IconButton(onClick = onClear) { Icon(GridIcons.Close, clearLabel, Modifier.size(18.dp), tint = colors.muted) }
    }
}

@Composable
private fun TypedField(
    label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth(),
    icon: ImageVector? = null, placeholder: String = "", singleLine: Boolean = true, supporting: String? = null,
    onClear: (() -> Unit)? = null,
) {
    val colors = GridTheme.colors
    val focus = LocalFocusManager.current
    FieldBox(label, icon.takeIf { onClear == null }, modifier, onClear, "Clear ${label.lowercase()}") {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else 4,
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = if (singleLine) ImeAction.Done else ImeAction.Default),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            decorationBox = { field ->
                Box {
                    if (value.isEmpty()) Text(placeholder, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
            },
        )
        if (supporting != null) Text(supporting, style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

@Composable
private fun Stats(vm: SheetViewModel, card: Card) {
    val stats = card.stats.take(3)
    fun set(key: String?, new: List<Stat>) = vm.updateCard(card.id, key) { it.copy(stats = new) }
    stats.forEachIndexed { i, stat ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            TypedField(
                label = "Stat ${i + 1}",
                value = stat.name,
                onValueChange = { v ->
                    set("stat$i:${card.id}", stats.mapIndexed { j, s -> if (j == i) s.copy(name = v.replace("\n", "").take(MAX_STAT_NAME)) else s })
                },
                modifier = Modifier.weight(1f),
            )
            for (k in 1..5) {
                Box(
                    Modifier.width(32.dp).height(48.dp)
                        .clickable(onClickLabel = "Set $k stars") {
                            val stars = if (k == stat.stars) k - 1 else k
                            set(null, stats.mapIndexed { j, s -> if (j == i) s.copy(stars = stars) else s })
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(if (k <= stat.stars) "★" else "☆", fontSize = 22.sp) }
            }
        }
    }
}
