package com.nbansal.grid.sheet

import com.nbansal.grid.layout.CardTemplate

/**
 * The text that travels with [slot] when it takes over the card's own text: what the card says now, except
 * that a caption only cut short (not edited) comes back whole.
 */
private fun Card.fullText(slot: Slot?): CardText {
    val whole = slot?.memo?.caption
    return if (whole != null && caption == whole.take(template.captionMax)) text.copy(caption = whole) else text
}

private fun Card.retarget(t: CardTemplate, slots: List<Slot>, words: CardText): Card {
    val labelWasDefault = label == defaultLabel(templateId)
    return copy(
        templateId = t.id,
        slots = slots,
        caption = words.caption.take(t.captionMax),
        date = words.date,
        location = words.location,
        showDate = words.showDate,
        showPlace = words.showPlace,
        label = if (templateId == t.id || !labelWasDefault) label else defaultLabel(t.id),
        stats = if (stats.isEmpty() || templateId != t.id && stats == defaultStats(templateId)) defaultStats(t.id) else stats,
    )
}

/** A single-window card of [t]; the slot keeps the caption only while [t] is too small for it. */
private fun Card.single(t: CardTemplate, slot: Slot, words: CardText): Card =
    retarget(t, listOf(slot.copy(memo = words.takeIf { it.caption.length > t.captionMax })), words)

/**
 * Changes the shape of the [targetIds] cards (all cards when empty).
 * single -> single keeps content; a multi-window target merges the targets' filled photos in order into
 * ceil(k/windows) cards (placed where the first target was); a single-window target splits a multi-photo
 * card into one card per filled photo. Each photo's own text is remembered in its slot, so it survives a
 * round trip.
 */
fun applyShape(cards: List<Card>, targetIds: Set<Long>, templateId: String, newId: () -> Long): List<Card> {
    val t = CardTemplate.byId(templateId)
    val targets = cards.filter { targetIds.isEmpty() || it.id in targetIds }
    if (targets.isEmpty() || targets.all { it.templateId == t.id }) return cards
    val targetSet = targets.map { it.id }.toSet()
    val n = t.windowCount

    if (n == 1) {
        return cards.flatMap { c ->
            if (c.id !in targetSet) return@flatMap listOf(c)
            val filled = c.filledSlots
            val first = filled.firstOrNull() ?: c.slots.firstOrNull() ?: Slot()
            val head = c.single(t, first, c.fullText(first))
            listOf(head) + filled.drop(1).map { s -> c.single(t, s, s.memo ?: c.text).copy(id = newId()) }
        }
    }

    // Multi-window: flatten filled slots of all targets, in order, each with its own text.
    val flat = targets.flatMap { c ->
        c.filledSlots.mapIndexed { i, s -> Triple(s, c, if (i == 0) c.fullText(s) else s.memo ?: c.text) }
    }
    val merged: List<Card> = if (flat.isEmpty()) {
        val c = targets.first()
        val words = c.fullText(c.slots.firstOrNull())
        val slots = emptySlots(t).mapIndexed { i, s -> if (i == 0 && words.caption.length > t.captionMax) s.copy(memo = words) else s }
        listOf(c.retarget(t, slots, words))
    } else {
        flat.chunked(n).mapIndexed { i, chunk ->
            val (_, owner, words) = chunk.first()
            val slots = chunk.map { (s, _, w) -> s.copy(memo = w) } + List(n - chunk.size) { Slot() }
            owner.retarget(t, slots, words).copy(id = if (i == 0) targets.first().id else newId())
        }
    }
    val out = mutableListOf<Card>()
    var emitted = false
    for (c in cards) {
        if (c.id !in targetSet) out += c
        else if (!emitted) { out += merged; emitted = true }
    }
    return out
}

/**
 * Applies a finished background import: every slot holding [original] gets [copy] (when the copy worked) and
 * the photo's EXIF date and place fill blanks. Used on the open sheet and on every undo snapshot.
 */
fun patchImport(cards: List<Card>, original: String, copy: String?, meta: PhotoMeta): List<Card> = cards.map { c ->
    val at = c.slots.indexOfFirst { it.uri == original }
    if (at < 0) return@map c
    val slots = c.slots.map { s ->
        if (s.uri != original) s else s.copy(
            uri = copy ?: original,
            memo = s.memo?.let { it.copy(date = it.date ?: meta.date, location = it.location.ifBlank { meta.location }) }
                ?: if (c.slots.size > 1) CardText(c.caption, meta.date, meta.location) else null,
        )
    }
    if (at != 0) c.copy(slots = slots)
    else c.copy(slots = slots, date = c.date ?: meta.date, location = c.location.ifBlank { meta.location })
}

/** The shared template of all [cards], or null when mixed/empty. */
fun commonTemplate(cards: List<Card>): CardTemplate? =
    cards.map { it.templateId }.distinct().singleOrNull()?.let { CardTemplate.byId(it) }
