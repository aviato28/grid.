package com.nbansal.grid.sheet

import com.nbansal.grid.filter.FilterSettings
import com.nbansal.grid.layout.CardTemplate
import com.nbansal.grid.layout.PRINT_AREA
import com.nbansal.grid.layout.packSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

/** Pure model rules: scope, Auto layout, history, memos, copies, packing, free spots, looks, import patching. */
class SheetModelTest {
    @get:Rule val tmp = TemporaryFolder()

    private var next = 100L
    private val gen = { next++ }
    private val date = LocalDate.of(2026, 11, 15)
    private val fake = TextMeasurer { t, s -> t.length * s * 0.5f }
    private fun card(id: Long, shape: String = "mini", caption: String = "") =
        newCard(id, CardTemplate.byId(shape), listOf("u$id")).copy(caption = caption)

    // 1. Scope
    @Test fun scopeAllChangesSheetAndKeepsOtherOverrides() {
        val own = CardStyle(frameColor = FrameColor.Sage)
        val s = SheetState(listOf(card(1).copy(styleOverride = own, filterOverride = FilterSettings("gold")), card(2)))
        val out = s.updateStyle(Scope.All) { it.copy(font = CaptionFont.Mono) }
        assertEquals(CaptionFont.Mono, out.style.font)
        assertEquals(own.copy(font = CaptionFont.Mono), out.cards[0].styleOverride)
        assertNull(out.cards[1].styleOverride)
        val f = s.updateFilter(Scope.All) { it.copy(warmth = 0.5f) }
        assertEquals(0.5f, f.filter.warmth)
        assertEquals(FilterSettings("gold", warmth = 0.5f), f.cards[0].filterOverride)
        assertNull(f.cards[1].filterOverride)
    }

    @Test fun scopeCardsOverridesOnlyThoseCards() {
        val s = SheetState(listOf(card(1), card(2)), CardStyle(frameColor = FrameColor.Cream))
        val out = s.updateStyle(Scope.Cards(setOf(2))) { it.copy(font = CaptionFont.Serif) }
        assertEquals(s.style, out.style)
        assertNull(out.cards[0].styleOverride)
        assertEquals(CardStyle(font = CaptionFont.Serif, frameColor = FrameColor.Cream), out.cards[1].styleOverride)
        assertEquals(out.cards[1].styleOverride, out.effectiveStyle(Scope.Cards(setOf(2))))
        assertEquals(s.style, out.effectiveStyle(Scope.All))
        val f = s.updateFilter(Scope.Cards(setOf(1))) { it.copy(filterId = "trix") }
        assertEquals("trix", f.effectiveFilter(Scope.Cards(setOf(1))).filterId)
        assertEquals("none", f.filter.filterId)
        assertNull(f.cards[1].filterOverride)
        assertEquals(Scope.All, Scope.of(emptySet()))
        assertEquals(Scope.Cards(setOf(3)), Scope.of(setOf(3L)))
    }

    // 2. Auto layout
    private fun lines(c: Card, style: CardStyle = CardStyle()): List<String> {
        val (layout, content) = c.shown(style)
        return layoutFooter(CardTemplate.Mini.footer!!, style.copy(layout = layout), content, fake).map { it.text }
    }

    @Test fun autoShowsOnlyWhatTheUserAccepted() {
        val c = card(1, caption = "hi").copy(date = date, location = "Goa")
        assertEquals(listOf("hi"), lines(c))
        assertEquals(listOf("hi", "15 Nov 2026"), lines(c.copy(showDate = true)))
        assertEquals(listOf("hi", "Goa"), lines(c.copy(showPlace = true)))
        assertEquals(listOf("hi", "15 Nov 2026 · Goa"), lines(c.copy(showDate = true, showPlace = true)))
        assertEquals(listOf("Goa"), lines(c.copy(caption = "", showPlace = true)))
        assertEquals(listOf("15 Nov 2026"), lines(c.copy(caption = "", showDate = true)))
        assertEquals(FooterLayout.CaptionOnly, c.shown(CardStyle()).first)
        // explicit layouts ignore the flags
        assertEquals(listOf("hi", "15 Nov 2026"), lines(c, CardStyle(layout = FooterLayout.CaptionAndDate)))
    }

    // 3. History
    @Test fun historyCoalescesWithinASecondAndCapsAt50() {
        var now = 0L
        val h = History<Int>({ now })
        h.record(0, "type"); now += 900
        h.record(1, "type"); now += 900 // still within 1 s of the previous edit
        h.record(2, "type")
        assertEquals(0, h.undo(3))
        assertFalse(h.canUndo)
        assertEquals(3, h.redo(0))
        h.record(3, "type"); now += 1001
        h.record(4, "type")
        assertEquals(4, h.undo(5))
        h.record(4, "type") // a new edit after undo never merges, and drops redo
        assertFalse(h.canRedo)
        assertEquals(4, h.undo(6))
        h.clear()
        repeat(60) { h.record(it) }
        var n = 0
        var cur = 60
        while (h.canUndo) { cur = h.undo(cur)!!; n++ }
        assertEquals(HISTORY_LIMIT, n)
        assertEquals(10, cur)
        h.patch { it + 1000 }
        assertEquals(1011, h.redo(cur))
    }

    // 4. Captions survive shape changes
    @Test fun mergeThenSplitRestoresEachPhotosText() {
        val cards = (1..3L).map { card(it, caption = "c$it").copy(date = date.plusDays(it), showDate = it == 2L, location = "p$it") }
        val strip = applyShape(cards, emptySet(), "strip", gen)
        assertEquals(1, strip.size)
        val back = applyShape(strip, emptySet(), "mini", gen)
        assertEquals(cards.map { it.text }, back.map { it.text })
        assertTrue(back.all { it.slots.single().memo == null })
    }

    @Test fun captionEditedAfterMergingWins() {
        val strip = applyShape(listOf(card(1, caption = "a"), card(2, caption = "b")), emptySet(), "strip", gen)
        val back = applyShape(listOf(strip[0].copy(caption = "us")), emptySet(), "mini", gen)
        assertEquals(listOf("us", "b"), back.map { it.caption })
    }

    @Test fun captionsCutBySmallShapesComeBack() {
        val long = "a rather long holiday caption".take(28)
        val stamp = applyShape(listOf(card(1, caption = long)), emptySet(), "stamp", gen)
        assertEquals(long.take(14), stamp[0].caption)
        assertEquals(long, applyShape(stamp, emptySet(), "mini", gen)[0].caption)
        // through a shared card and back, too
        val merged = applyShape(stamp + card(2), emptySet(), "strip", gen)
        assertEquals(long, merged[0].caption)
        assertEquals(long, applyShape(merged, emptySet(), "classic", gen)[0].caption)
        // but an edit on the small shape is kept
        val edited = listOf(stamp[0].copy(caption = "new"))
        assertEquals("new", applyShape(edited, emptySet(), "mini", gen)[0].caption)
    }

    // 5. Copies
    @Test fun copiesExpandAreCappedAndItemsKeepTheCardIndex() {
        val cards = listOf(card(1).copy(copies = 3), card(2), card(3).copy(copies = 2))
        assertEquals(listOf(0, 0, 0, 1, 2, 2), expandCopies(cards))
        assertEquals(listOf(0, 0, 0, 1, 2, 2), packCards(cards).flatMap { p -> p.items.map { it.index } })
        assertEquals(2, packCards(listOf(card(1).copy(copies = 10))).size)
        val many = (1..15L).map { card(it) }
        val capped = withCopies(many, Scope.All, 99)
        assertEquals(MAX_PRINTED, expandCopies(capped).size)
        assertEquals(MAX_COPIES, capped[0].copies)
        assertEquals(1, capped.last().copies)
        assertEquals(MAX_PRINTED, expandCopies(many.map { it.copy(copies = 20) }).size)
        assertEquals(15, expandCopies(many.map { it.copy(copies = 20) }).distinct().size)
        assertEquals(listOf(4, 1), withCopies(listOf(card(1), card(2)), Scope.Cards(setOf(1)), 4).map { it.copies })
    }

    // 6. Packing decides
    private fun order(cards: List<Card>) = packCards(cards).flatMap { p -> p.items.map { it.index } }

    @Test fun keepsUserOrderUnlessGroupingSavesAPage() {
        val few = listOf(card(1), card(2, "classic"), card(3))
        assertEquals(listOf(0, 1, 2), order(few))
        val shapes = List(10) { if (it % 2 == 0) "mini" else "classic" }
        val cards = shapes.mapIndexed { i, s -> card(i + 1L, s) }
        val t = cards.map { it.template }
        assertTrue(packSheet(t, true).size < packSheet(t, false).size)
        assertEquals(packSheet(t, true).size, packCards(cards).size)
        assertEquals((0 until 10 step 2) + (1 until 10 step 2), order(cards))
    }

    // 7. Free spots
    @Test fun freeSpotsFillTheLastPageWithoutMovingCards() {
        assertEquals(0, freeSpots(emptyList()))
        val three = (1..3L).map { card(it) }
        val page = packCards(three).single()
        assertEquals(6, page.free.size)
        assertEquals(6, freeSpots(three))
        val full = packCards((1..9L).map { card(it) }).single()
        assertEquals(full.items.take(3).map { it.rect }, page.items.map { it.rect })
        assertEquals(full.items.drop(3).map { it.rect }, page.free)
        assertTrue(full.free.isEmpty())
        assertTrue(page.marks.all { m -> m.y1 <= 285f && m.x1 >= 0f })
        assertEquals(8, freeSpots((1..10L).map { card(it) }))
        // the most common shape of the last page
        val mixed = listOf(card(1, "passport"), card(2, "passport"), card(3))
        val r = freeSpotRects(mixed)
        assertTrue(r.isNotEmpty())
        assertTrue(r.all { it.width == 35f && it.left >= PRINT_AREA.left && it.bottom <= PRINT_AREA.bottom })
        for (a in r) for (b in packCards(mixed)[0].items.map { it.rect }) {
            assertFalse(a.left < b.right - .01f && b.left < a.right - .01f && a.top < b.bottom - .01f && b.top < a.bottom - .01f)
        }
        assertEquals(1, packCards(mixed).size)
    }

    // 8. Looks
    @Test fun looksApplyAndMatchByScope() {
        assertEquals(
            listOf("Classic", "Summer ’98", "Noir", "Love letter", "Airmail", "Gallery", "Garden", "Blue hour"),
            Looks.BuiltIn.map { it.name },
        )
        assertEquals(Looks.BuiltIn.size, Looks.BuiltIn.map { it.style to it.filter }.distinct().size)
        val noir = Looks.BuiltIn[2]
        val love = Looks.BuiltIn[3]
        val start = SheetState(listOf(card(1), card(2)))
        assertEquals(Looks.Classic, start.matchingLook(Scope.All, Looks.BuiltIn))
        val one = start.applyLook(Scope.Cards(setOf(2)), noir)
        assertNull(one.matchingLook(Scope.All, Looks.BuiltIn))
        assertEquals(noir, one.matchingLook(Scope.Cards(setOf(2)), Looks.BuiltIn))
        assertNull(one.cards[0].styleOverride)
        val all = one.applyLook(Scope.All, love)
        assertEquals(love.style, all.style)
        assertEquals(love.filter, all.filter)
        assertTrue(all.cards.all { it.styleOverride == null && it.filterOverride == null })
        assertEquals(love, all.matchingLook(Scope.All, Looks.BuiltIn))
    }

    @Test fun customLooksRoundTripAsJson() {
        val file = File(tmp.newFolder(), "looks.json")
        val store = LookStore(file)
        assertTrue(store.load().isEmpty())
        val mine = Look("x", "Mine", CardStyle(font = CaptionFont.Marker), FilterSettings("sepia", 0.3f), custom = true)
        store.save(listOf(mine))
        assertEquals(listOf(mine), LookStore(file).load())
        assertFalse(File(file.path + ".tmp").exists())
        file.writeText("not json")
        assertTrue(store.load().isEmpty())
    }

    // 3 and 4. Background import
    @Test fun importPatchSwapsUrisAndFillsBlanksOnly() {
        val meta = PhotoMeta(date, "Rome")
        val single = card(1).copy(location = "Home")
        val out = patchImport(listOf(single), "u1", "file://a", meta)[0]
        assertEquals("file://a", out.slots[0].uri)
        assertEquals(date, out.date)
        assertEquals("Home", out.location)
        assertFalse(out.showDate || out.showPlace)
        val strip = newCard(2, CardTemplate.PhotoStrip, listOf("a", "b"))
        val s = patchImport(listOf(strip), "b", "file://b", meta)[0]
        assertNull(s.date)
        assertEquals(date, s.slots[1].memo!!.date)
        assertEquals("u9", patchImport(listOf(card(9)), "u9", null, meta)[0].slots[0].uri)
    }
}
