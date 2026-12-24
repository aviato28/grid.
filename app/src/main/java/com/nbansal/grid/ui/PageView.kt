package com.nbansal.grid.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nbansal.grid.layout.PlacedCard
import com.nbansal.grid.layout.RectMm
import com.nbansal.grid.layout.SheetPage
import com.nbansal.grid.sheet.Card
import com.nbansal.grid.sheet.CardStyle
import com.nbansal.grid.filter.FilterSettings
import com.nbansal.grid.sheet.SheetViewModel
import com.nbansal.grid.ui.theme.GridTheme
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val PREVIEW_PX_PER_MM = 5f
private const val EDGE_FLIP_MS = 600L

/** A card being held: it was pressed at [start] and the finger is now at [at] (both in the pager's box). */
private data class Held(
    val card: Int, val item: PlacedCard, val image: ImageBitmap, val rect: Rect, val start: Offset, val at: Offset, val moved: Boolean,
)

/** Where a drop would put the card: before or after card index [index], marked by a bar at [bar]. */
private data class Drop(val index: Int, val after: Boolean, val bar: Rect)

private fun RectMm.on(page: Rect, mmWide: Float): Rect {
    val s = page.width / mmWide
    return Rect(page.left + left * s, page.top + top * s, page.left + right * s, page.top + bottom * s)
}

/**
 * The A4 pages side by side. Tap a card to open it, long press to select, long press and move to reorder
 * (holding near the left or right edge flips the page). Free spots are dashed outlines that add photos.
 */
@Composable
fun PagesView(
    vm: SheetViewModel, pages: List<SheetPage>, cards: List<Card>, sheetStyle: CardStyle, sheetFilter: FilterSettings,
    selection: Set<Long>, pager: PagerState, modifier: Modifier = Modifier, enabled: Boolean = true,
    onTap: (card: Int) -> Unit, onLongPress: (card: Int) -> Unit, onMove: (from: Int, to: Int) -> Unit, onFreeSpot: () -> Unit,
) {
    val accent = GridTheme.colors.accent
    val haptic = LocalHapticFeedback.current
    val places = remember { mutableStateMapOf<Int, Rect>() }
    val images = remember { mutableStateMapOf<Int, ImageBitmap>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var width by remember { mutableStateOf(0) }
    var held by remember { mutableStateOf<Held?>(null) }
    val now by rememberUpdatedState(pages)
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)
    val move by rememberUpdatedState(onMove)
    val freeSpot by rememberUpdatedState(onFreeSpot)
    val mmWide = vm.paper.widthMm

    fun pageRect(i: Int) = places[i]?.translate(-origin.x, -origin.y)

    fun dropFor(h: Held, barPx: Float): Drop? {
        val i = pager.currentPage
        val rect = pageRect(i) ?: return null
        val items = pages.getOrNull(i)?.items.orEmpty()
        fun distance(r: Rect): Float {
            val dx = maxOf(r.left - h.at.x, 0f, h.at.x - r.right)
            val dy = maxOf(r.top - h.at.y, 0f, h.at.y - r.bottom)
            return dx * dx + dy * dy
        }
        val target = items.minByOrNull { distance(it.rect.on(rect, mmWide)) } ?: return null
        val r = target.rect.on(rect, mmWide)
        val after = h.at.y > r.bottom || (h.at.y >= r.top && h.at.x > r.center.x)
        val x = if (after) r.right else r.left
        return Drop(target.index, after, Rect(x - barPx / 2, r.top, x + barPx / 2, r.bottom))
    }

    val barPx = with(LocalDensity.current) { 4.dp.toPx() }
    val edgePx = with(LocalDensity.current) { 32.dp.toPx() }
    val edge = held?.takeIf { it.moved }?.let { if (it.at.x < edgePx) -1 else if (it.at.x > width - edgePx) 1 else 0 } ?: 0
    LaunchedEffect(edge) {
        while (edge != 0) {
            delay(EDGE_FLIP_MS)
            val next = pager.currentPage + edge
            if (next !in 0 until pager.pageCount) break
            pager.animateScrollToPage(next)
        }
    }
    val dropNow by rememberUpdatedState({ h: Held -> dropFor(h, barPx) })

    val rendered = remember { mutableStateMapOf<Int, SheetPage>() }
    val developing = rememberDeveloping(vm, pages, cards, pager.currentPage, rendered[pager.currentPage])

    Box(
        modifier
            .onGloballyPositioned { origin = it.positionInRoot() }
            .onSizeChanged { width = it.width }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var cancelled = false
                    // Null with cancelled false means the finger is still down: a long press.
                    val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        waitForUpOrCancellation().also { cancelled = it == null }
                    }
                    if (cancelled) return@awaitEachGesture
                    val i = pager.currentPage
                    val rect = pageRect(i) ?: return@awaitEachGesture
                    val page = now.getOrNull(i) ?: return@awaitEachGesture
                    val item = page.items.firstOrNull { it.rect.on(rect, mmWide).contains(down.position) }
                    if (up != null) {
                        up.consume()
                        if (item != null) tap(item.index)
                        else if (page.free.any { it.on(rect, mmWide).contains(down.position) }) freeSpot()
                        return@awaitEachGesture
                    }
                    val image = images[i]
                    if (item == null || image == null) return@awaitEachGesture
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    var h = Held(item.index, item, image, item.rect.on(rect, mmWide), down.position, down.position, false)
                    held = h
                    var released = false
                    try {
                        while (true) {
                            // Initial pass, so the pager underneath never scrolls with a held card.
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            event.changes.forEach { it.consume() }
                            if (!change.pressed) {
                                released = true
                                break
                            }
                            val moved = h.moved || (change.position - h.start).getDistance() > viewConfiguration.touchSlop
                            h = h.copy(at = change.position, moved = moved)
                            held = h
                        }
                        if (released) {
                            if (!h.moved) longPress(h.card)
                            else dropNow(h)?.let { d ->
                                var to = d.index + if (d.after) 1 else 0
                                if (h.card < to) to--
                                move(h.card, to)
                            }
                        }
                    } finally {
                        held = null
                    }
                }
            },
    ) {
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = held == null, key = { it }) { i ->
            Box(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                val page = pages.getOrNull(i) ?: return@Box
                DisposableEffect(i) { onDispose { places.remove(i); images.remove(i); rendered.remove(i) } }
                PagePreview(
                    vm, page, cards, sheetStyle, sheetFilter, selection, lifted = held?.card,
                    onImage = { images[i] = it; rendered[i] = page }, developing = developing, onPlaced = { places[i] = it },
                    onTap = onTap, onLongPress = onLongPress, onFreeSpot = onFreeSpot,
                )
            }
        }
        held?.let { h ->
            // Under the see-through card and a little longer than it, so it shows.
            if (h.moved) dropFor(h, barPx)?.let { d ->
                Canvas(Modifier.fillMaxSize()) {
                    val bar = Rect(d.bar.left, d.bar.top - 2 * barPx, d.bar.right, d.bar.bottom + 2 * barPx)
                    drawRoundRect(accent, bar.topLeft, bar.size, CornerRadius(barPx / 2))
                }
            }
            LiftedCard(h, mmWide)
        }
    }
}

/** The held card, cut from the page already rendered, floating under the finger. */
@Composable
private fun LiftedCard(h: Held, mmWide: Float) {
    val at = h.rect.topLeft + (h.at - h.start)
    with(LocalDensity.current) {
        Canvas(
            Modifier
                .offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }
                .size(h.rect.width.toDp(), h.rect.height.toDp())
                .graphicsLayer { scaleX = 1.05f; scaleY = 1.05f; alpha = 0.93f }
                .shadow(12.dp),
        ) {
            val s = h.image.width / mmWide
            val r = h.item.rect
            drawImage(
                h.image,
                srcOffset = IntOffset((r.left * s).roundToInt(), (r.top * s).roundToInt()),
                srcSize = IntSize((r.width * s).roundToInt(), (r.height * s).roundToInt()),
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            )
        }
    }
}

@Composable
private fun PagePreview(
    vm: SheetViewModel, page: SheetPage, cards: List<Card>, sheetStyle: CardStyle, sheetFilter: FilterSettings, selection: Set<Long>,
    lifted: Int?, developing: Developing, onImage: (ImageBitmap) -> Unit, onPlaced: (Rect) -> Unit,
    onTap: (Int) -> Unit, onLongPress: (Int) -> Unit, onFreeSpot: () -> Unit,
) {
    // Only this page's cards matter: changes elsewhere do not trigger a re-render.
    val pageCards = page.items.map { cards.getOrNull(it.index) }
    val sameShape = page.items.map { it.index }.map { i -> cards.take(i).count { c -> c.templateId == cards.getOrNull(i)?.templateId } }
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(pageCards, sameShape, page, sheetStyle, sheetFilter) {
        if (pageCards.any { it == null }) return@LaunchedEffect
        vm.renderPreview(page, cards, sheetStyle, sheetFilter, PREVIEW_PX_PER_MM).asImageBitmap().let {
            image = it
            onImage(it)
        }
    }
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(
        Modifier
            .aspectRatio(vm.paper.widthMm / vm.paper.heightMm)
            .shadow(8.dp)
            .background(Color.White)
            .onSizeChanged { size = it }
            .onGloballyPositioned { onPlaced(Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat()))) },
    ) {
        image?.let {
            Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            DevelopOverlay(developing, page, cards, it, vm.paper.widthMm)
        }
        Marks(vm.paper.widthMm, page, cards, selection, lifted)
        // Touch is handled by PagesView; these describe the cards to accessibility services (and tests).
        val s = size.width / vm.paper.widthMm
        @Composable
        fun target(r: RectMm, modifier: Modifier) = with(LocalDensity.current) {
            Box(Modifier.offset((r.left * s).toDp(), (r.top * s).toDp()).size((r.width * s).toDp(), (r.height * s).toDp()).then(modifier))
        }
        for (item in page.items) {
            val card = cards.getOrNull(item.index) ?: continue
            target(
                item.rect,
                Modifier.semantics {
                    contentDescription = "Card ${item.index + 1}"
                    selected = card.id in selection
                    onClick { onTap(item.index); true }
                    onLongClick("Select") { onLongPress(item.index); true }
                },
            )
        }
        for (r in page.free) target(r, Modifier.semantics { contentDescription = "Free spot, add photos"; onClick { onFreeSpot(); true } })
    }
}

/** Selection marks, the hole left by a lifted card and the free spots. On screen only, never printed. */
@Composable
private fun Marks(mmWide: Float, page: SheetPage, cards: List<Card>, selection: Set<Long>, lifted: Int?) {
    val colors = GridTheme.colors
    val check = rememberVectorPainter(GridIcons.Check)
    // The page is white in both themes, so these do not follow them.
    val dash = Color(0xFF9B958A)
    Canvas(Modifier.fillMaxSize()) {
        val whole = Rect(Offset.Zero, size)
        for (r in page.free) {
            val box = r.on(whole, mmWide).deflate(3.dp.toPx())
            drawRoundRect(
                dash, box.topLeft, box.size, CornerRadius(6.dp.toPx()),
                style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
            )
            plus(box, dash)
        }
        for (item in page.items) {
            val box = item.rect.on(whole, mmWide)
            if (item.index == lifted) drawRect(Color.White.copy(alpha = 0.7f), box.topLeft, box.size)
            if (cards.getOrNull(item.index)?.id !in selection) continue
            val border = 3.dp.toPx()
            drawRect(colors.accent.copy(alpha = 0.16f), box.topLeft, box.size)
            val inner = box.deflate(border / 2)
            drawRect(colors.accent, inner.topLeft, inner.size, style = Stroke(border))
            val radius = 11.dp.toPx()
            val c = Offset(box.right - radius - 4.dp.toPx(), box.top + radius + 4.dp.toPx())
            drawCircle(colors.accent, radius, c)
            val icon = Size(16.dp.toPx(), 16.dp.toPx())
            translate(c.x - icon.width / 2, c.y - icon.height / 2) {
                with(check) { draw(icon, colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(colors.onAccent)) }
            }
        }
    }
}

private fun DrawScope.plus(box: Rect, color: Color) {
    val a = minOf(7.dp.toPx(), box.width / 4)
    val c = box.center
    drawLine(color, Offset(c.x - a, c.y), Offset(c.x + a, c.y), 1.6.dp.toPx(), StrokeCap.Round)
    drawLine(color, Offset(c.x, c.y - a), Offset(c.x, c.y + a), 1.6.dp.toPx(), StrokeCap.Round)
}
