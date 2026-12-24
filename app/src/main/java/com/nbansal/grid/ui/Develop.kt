package com.nbansal.grid.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nbansal.grid.layout.PlacedCard
import com.nbansal.grid.layout.RectMm
import com.nbansal.grid.layout.SheetPage
import com.nbansal.grid.sheet.Card
import com.nbansal.grid.sheet.SheetViewModel
import kotlin.math.roundToInt

private const val DEVELOP_MS = 2200f
private const val STAGGER_MS = 90f
private const val DROP_MS = 250f

/** The flat colour of an undeveloped print. */
private val Undeveloped = Color(0xFFCBD3C6)

/**
 * The cards [waiting] to develop and the ones [running]; [time] (ms) is read while drawing only, so the
 * animation never recomposes.
 */
class Developing(val waiting: Set<Long>, val running: Set<Long>, val time: () -> Float)

/**
 * Develops newly added cards once: it starts when page [current] holds some of them and has been [rendered],
 * ends with a light tap, and is skipped when the system has animations turned off.
 */
@Composable
fun rememberDeveloping(
    vm: SheetViewModel, pages: List<SheetPage>, cards: List<Card>, current: Int, rendered: SheetPage?,
): Developing {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val fresh by vm.fresh.collectAsStateWithLifecycle()
    val clock = remember { Animatable(0f) }
    var batch by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var length by remember { mutableFloatStateOf(0f) }
    val off = remember(fresh) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val page = pages.getOrNull(current)
    val here = page?.items.orEmpty().mapNotNull { cards.getOrNull(it.index)?.id }.filter { it in fresh }
    val ready = page != null && rendered == page
    LaunchedEffect(off, ready, here.toSet()) {
        if (off) {
            vm.takeFresh(fresh)
        } else if (ready && here.isNotEmpty()) {
            clock.snapTo(0f)
            length = DEVELOP_MS + DROP_MS + STAGGER_MS * (here.size - 1)
            batch = here.toSet()
            vm.takeFresh(batch)
        }
    }
    LaunchedEffect(batch) {
        if (batch.isEmpty()) return@LaunchedEffect
        clock.animateTo(length, tween(length.toInt(), easing = LinearEasing))
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        batch = emptySet()
    }
    // Cards still waiting are covered from their first frame, so they never flash in full colour.
    return Developing(if (off) emptySet() else fresh, batch) { clock.value }
}

/** [window] of a card, as millimetres on the page. */
private fun PlacedCard.onPage(window: RectMm): RectMm =
    if (rotated) RectMm(rect.right - window.bottom, rect.top + window.left, rect.right - window.top, rect.top + window.right)
    else RectMm(rect.left + window.left, rect.top + window.top, rect.left + window.right, rect.top + window.bottom)

/**
 * Drawn over the rendered page, never printed: each developing card is lifted off its place (cut from the same
 * bitmap), its photos fade in from flat grey-green, then it drops back.
 */
@Composable
fun DevelopOverlay(developing: Developing, page: SheetPage, cards: List<Card>, image: ImageBitmap, mmWide: Float) {
    if (developing.waiting.isEmpty() && developing.running.isEmpty()) return
    Canvas(Modifier.fillMaxSize()) {
        var order = 0
        for (item in page.items) {
            val card = cards.getOrNull(item.index) ?: continue
            val waiting = card.id in developing.waiting
            if (!waiting && card.id !in developing.running) continue
            val i = order++
            val t = if (waiting) 0f else developing.time() - i * STAGGER_MS
            if (t < DEVELOP_MS + DROP_MS) developCard(item, card, image, mmWide, t.coerceAtLeast(0f), if (i % 2 == 0) -2.5f else 2f)
        }
    }
}

private fun DrawScope.developCard(item: PlacedCard, card: Card, image: ImageBitmap, mmWide: Float, t: Float, tilt: Float) {
    val s = size.width / mmWide
    fun RectMm.px() = Rect(left * s, top * s, right * s, bottom * s)
    val box = item.rect.px()
    val developed = (t / DEVELOP_MS).coerceAtMost(1f)
    val settle = ((t - DEVELOP_MS) / DROP_MS).coerceIn(0f, 1f)
    val lift = 1f - settle * settle
    val hidden = 1f - developed * developed
    drawRect(Color.White, box.topLeft, box.size)
    withTransform({
        rotate(tilt * lift, box.center)
        scale(1f + 0.05f * lift, 1f + 0.05f * lift, box.center)
    }) {
        for (k in 1..3) {
            val spread = k * 1.5.dp.toPx() * lift
            drawRect(
                Color.Black.copy(alpha = 0.05f * lift), box.topLeft + Offset(-spread / 2, spread / 2), box.inflate(spread / 2).size,
            )
        }
        val px = image.width / mmWide
        val r = item.rect
        drawImage(
            image,
            srcOffset = IntOffset((r.left * px).roundToInt(), (r.top * px).roundToInt()),
            srcSize = IntSize((r.width * px).roundToInt(), (r.height * px).roundToInt()),
            dstOffset = IntOffset(box.left.roundToInt(), box.top.roundToInt()),
            dstSize = IntSize(box.width.roundToInt(), box.height.roundToInt()),
        )
        for (window in card.template.photoWindows) {
            val w = item.onPage(window).px().inflate(1f) // no hairline of colour round the edge
            drawRect(Undeveloped.copy(alpha = hidden), w.topLeft, w.size)
        }
    }
}
