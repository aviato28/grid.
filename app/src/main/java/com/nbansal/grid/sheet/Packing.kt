package com.nbansal.grid.sheet

import com.nbansal.grid.layout.RectMm
import com.nbansal.grid.layout.SheetPage
import com.nbansal.grid.layout.groupedOrder
import com.nbansal.grid.layout.packSheet

const val MAX_COPIES = 20
const val MAX_PRINTED = 200

/** Card index of every printed instance, in order. Extra copies are dropped past [MAX_PRINTED]. */
fun expandCopies(cards: List<Card>): List<Int> {
    var spare = (MAX_PRINTED - cards.size).coerceAtLeast(0)
    return cards.indices.flatMap { i ->
        val extra = minOf(cards[i].copies.coerceIn(1, MAX_COPIES) - 1, spare)
        spare -= extra
        List(1 + extra) { i }
    }.take(MAX_PRINTED)
}

/** Sets [n] copies on the cards in [scope], giving earlier cards priority when [MAX_PRINTED] is reached. */
fun withCopies(cards: List<Card>, scope: Scope, n: Int): List<Card> {
    val want = n.coerceIn(1, MAX_COPIES)
    var spare = (MAX_PRINTED - cards.sumOf { if (it.id in scope) 1 else it.copies }).coerceAtLeast(0)
    return cards.map { c ->
        if (c.id !in scope) c else {
            val extra = minOf(want - 1, spare)
            spare -= extra
            c.copy(copies = 1 + extra)
        }
    }
}

/**
 * The printed pages of a sheet; each item's index is the CARD index (copies repeat it). Cards stay in the user's
 * order unless grouping same shapes needs fewer pages. The last page is laid out as if its free spots
 * ([SheetPage.free]) were filled, so filling one never moves the other cards.
 */
fun packCards(cards: List<Card>): List<SheetPage> {
    val instances = expandCopies(cards)
    if (instances.isEmpty()) return emptyList()
    val templates = instances.map { cards[it].template }
    val grouped = packSheet(templates, true).size < packSheet(templates, false).size
    val order = if (grouped) groupedOrder(templates) else templates.indices.toList()
    val ordered = order.map { templates[it] }
    val pages = packSheet(ordered, false)

    val common = pages.last().items.map { ordered[it.index] }.groupingBy { it }.eachCount().maxBy { it.value }.key
    var free = 0
    while (instances.size + free < MAX_PRINTED && packSheet(ordered + List(free + 1) { common }, false).size == pages.size) free++

    val laid = if (free == 0) pages else packSheet(ordered + List(free) { common }, false, ghosts = free)
    return laid.map { p -> p.copy(items = p.items.map { it.copy(index = instances[order[it.index]]) }) }
}

/** Where more cards fit on the last page without starting a new one. */
fun freeSpotRects(cards: List<Card>): List<RectMm> = packCards(cards).lastOrNull()?.free.orEmpty()

fun freeSpots(cards: List<Card>): Int = freeSpotRects(cards).size
