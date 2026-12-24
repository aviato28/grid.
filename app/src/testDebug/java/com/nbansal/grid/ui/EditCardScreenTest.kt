package com.nbansal.grid.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.nbansal.grid.layout.CardTemplate
import com.nbansal.grid.sheet.CaptionFont
import com.nbansal.grid.sheet.Looks
import com.nbansal.grid.sheet.Scope
import com.nbansal.grid.sheet.SheetViewModel
import com.nbansal.grid.ui.theme.GridTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import androidx.compose.ui.unit.dp
import org.junit.Test
import java.time.LocalDate

class EditCardScreenTest : ScreenTest() {
    private var closed = 0
    private var lastRemoved = 0

    private fun open(n: Int = 9, at: Int = 3, dark: Boolean = false, before: (SheetViewModel) -> Unit = {}): SheetViewModel {
        val vm = sheetOf(n)
        before(vm)
        show(dark) { EditCardScreen(vm, at, onLastRemoved = { lastRemoved++ }) { closed++ } }
        return vm
    }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun tapDescribed(description: String) {
        compose.onNodeWithContentDescription(description).performClick()
        compose.waitForIdle()
    }

    private fun node(description: String) = compose.onNodeWithContentDescription(description)

    private fun title(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    // ---- Behaviour ------------------------------------------------------------------------------------------

    @Test fun typingChangesOnlyThatCardAndUndoRestoresIt() {
        val vm = open()
        val before = vm.cards.value.map { it.caption }
        node("Caption on the card").performTextReplacement("the queen")
        compose.waitForIdle()
        assertEquals(before.toMutableList().also { it[3] = "the queen" }, vm.cards.value.map { it.caption })
        tapDescribed("Undo")
        assertEquals(before, vm.cards.value.map { it.caption })
        title("Card 4 of 9")
    }

    @Test fun swipingOnThePhotoGoesToTheNextCardWithoutCroppingIt() {
        val vm = open()
        val slots = vm.cards.value.map { it.slots }
        node("Photo, crop").performTouchInput { swipeLeft(startX = right - 10f, endX = left - 200f, durationMillis = 150) }
        settle()
        title("Card 5 of 9")
        assertEquals(slots, vm.cards.value.map { it.slots })
    }

    @Test fun tappingThePhotoCropsAndDraggingPansInsteadOfSwiping() {
        val vm = open()
        vm.setCrop(vm.cards.value[3].id, 0, 2f, 0f, 0f)
        settle()
        tapDescribed("Photo, crop")
        compose.onNodeWithText("Pinch to zoom, drag to move.").assertIsDisplayed()
        node("Photo, crop").performTouchInput { down(center); moveBy(Offset(60f, 0f)); moveBy(Offset(60f, 0f)); up() }
        compose.waitForIdle()
        assertTrue(vm.cards.value[3].slots[0].panX > 0f)
        title("Card 4 of 9")
        tap("Done")
        compose.onNodeWithText("Pinch to zoom, drag to move.").assertDoesNotExist()
        assertEquals(0, closed)
    }

    @Test fun aPinchStartsCroppingAndZoomsAsOneStep() {
        val vm = open()
        val before = vm.cards.value[3].slots[0]
        node("Photo, crop").performTouchInput {
            down(0, center + Offset(-40f, 0f))
            down(1, center + Offset(40f, 0f))
            repeat(5) {
                updatePointerBy(0, Offset(-20f, 0f))
                updatePointerBy(1, Offset(20f, 0f))
                move()
            }
            up(0)
            up(1)
        }
        compose.waitForIdle()
        assertTrue(vm.cards.value[3].slots[0].zoom > 1.5f)
        compose.onNodeWithText("Pinch to zoom, drag to move.").assertIsDisplayed()
        vm.undo()
        assertEquals(before, vm.cards.value[3].slots[0])
    }

    @Test fun aLookAppliedHereChangesOnlyThisCard() {
        val vm = open()
        tap("Look")
        tap("Noir")
        val noir = Looks.BuiltIn.first { it.id == "noir" }
        assertEquals(noir.style, vm.cards.value[3].styleOverride)
        assertTrue(vm.cards.value.filterIndexed { i, _ -> i != 3 }.all { it.styleOverride == null && it.filterOverride == null })
        assertEquals(Looks.Classic, vm.matchingLook(Scope.Cards(setOf(vm.cards.value[0].id))))
        tap("Fine-tune")
        compose.onNodeWithText("Noir · this card").assertIsDisplayed()
    }

    @Test fun removeOffersUndoAndComesBackToTheCard() {
        val vm = open()
        val ids = vm.cards.value.map { it.id }
        tap("Remove")
        assertEquals(ids - ids[3], vm.cards.value.map { it.id })
        title("Card 4 of 8")
        compose.onNodeWithText("Card removed").assertIsDisplayed()
        tap("Undo")
        settle()
        assertEquals(ids, vm.cards.value.map { it.id })
        title("Card 4 of 9")
        assertEquals(0, closed)
    }

    @Test fun removingTheOnlyCardClosesOnce() {
        val vm = open(1, 0)
        tap("Remove")
        settle()
        assertTrue(vm.cards.value.isEmpty())
        assertEquals(1, closed)
        assertEquals(1, lastRemoved)
    }

    @Test fun undoThatRemovesCardsKeepsTheSameCardOnScreen() {
        val vm = open(9, 2)
        val ids = vm.cards.value.map { it.id }
        vm.remove(ids[0])
        settle()
        title("Card 2 of 8")
        vm.undo()
        settle()
        title("Card 3 of 9")
    }

    @Test fun dateAndPlaceAreAddedByTappingAndCleared() {
        val vm = open()
        val card = { vm.cards.value[3] }
        compose.onNodeWithText("Date · tap to add").assertIsDisplayed()
        tap("16 Aug 2026")
        assertTrue(card().showDate)
        tapDescribed("Clear date")
        assertTrue(!card().showDate)
        assertEquals(LocalDate.of(2026, 8, 16), card().date)
        tap("Goa")
        assertTrue(card().showPlace)
        tapDescribed("Clear place")
        assertTrue(!card().showPlace)
        node("Place").assertDoesNotExist()
        assertTrue(vm.cards.value.filterIndexed { i, _ -> i != 3 }.none { it.showDate || it.showPlace })
    }

    @Test fun otherShapesAreTypedInFieldsUnderTheCard() {
        val vm = open(before = { it.applyShape("ticket", Scope.All) })
        node("Caption on the card").assertDoesNotExist()
        node("Title").performTextReplacement("goa or bust")
        node("Label").performTextReplacement("VIP")
        compose.waitForIdle()
        assertEquals("goa or bust", vm.cards.value[3].caption)
        assertEquals("VIP", vm.cards.value[3].label)
    }

    @Test fun captionOnAllCardsFromTheMenu() {
        val vm = open()
        val before = vm.cards.value.map { it.caption }
        tapDescribed("More options")
        tap("Use this caption on all cards")
        assertTrue(vm.cards.value.all { it.caption == "the boss" })
        tap("Undo")
        assertEquals(before, vm.cards.value.map { it.caption })
    }

    @Test fun copiesApplyToThisCardOnly() {
        val vm = open()
        assertNull(vm.cards.value[3].styleOverride)
        tap("Copies")
        tapDescribed("More copies")
        assertEquals(2, vm.cards.value[3].copies)
        assertEquals(1, vm.cards.value[2].copies)
    }

    @Test fun theCropPillKeepsClearOfTheFieldsAndNothingMoves() {
        open()
        fun dateTop() = compose.onNodeWithText("Date · tap to add").fetchSemanticsNode().boundsInRoot.top
        val before = dateTop()
        tapDescribed("Photo, crop")
        val pill = compose.onNodeWithText("Done").fetchSemanticsNode().boundsInRoot
        assertEquals(before, dateTop(), 0.5f)
        assertTrue(dateTop() - pill.bottom >= with(compose.density) { 8.dp.toPx() } - 0.5f)
    }

    @Test fun lookThumbsShowTheCardBeingEditedOrTheFirstSelected() {
        val vm = sheetOf(5)
        val cards = vm.cards.value
        for (picked in listOf(listOf(cards[3]), listOf(cards[4], cards[2]))) {
            val sample = vm.lookSample(cards, Scope.Cards(picked.map { it.id }.toSet()))
            val first = picked.minBy { cards.indexOf(it) }
            assertEquals(first.caption, sample.caption)
            assertEquals(first.slots[0], sample.slots[0])
        }
        assertEquals(cards[0].caption, vm.lookSample(cards).caption)
    }

    @Test fun theFieldLiesOnThePrintedLine() {
        val vm = open()
        for (font in listOf(CaptionFont.Handwritten, CaptionFont.Script, CaptionFont.Typewriter)) {
            vm.updateStyle(Scope.All) { it.copy(font = font) }
            settle()
            val field = node("Caption on the card").fetchSemanticsNode()
            val layouts = mutableListOf<TextLayoutResult>()
            compose.runOnUiThread { field.config[SemanticsActions.GetTextLayoutResult].action!!(layouts) }
            val line = layouts.single()
            val middle = field.positionInRoot.x + (line.getLineLeft(0) + line.getLineRight(0)) / 2
            // Centred captions print on the middle of the card, which is the middle of the screen.
            assertEquals("$font", compose.activity.window.decorView.width / 2f, middle, 2f)
        }
    }

    @Test fun theCardAndCropSurviveRecreation() {
        val vm = sheetOf(9)
        val restore = StateRestorationTester(compose)
        restore.setContent { GridTheme { EditCardScreen(vm, 3) {} } }
        settle()
        node("Photo, crop").performTouchInput { swipeLeft(startX = right - 10f, endX = left - 200f, durationMillis = 150) }
        settle()
        tapDescribed("Photo, crop")
        restore.emulateSavedInstanceStateRestore()
        settle()
        title("Card 5 of 9")
        compose.onNodeWithText("Pinch to zoom, drag to move.").assertIsDisplayed()
    }

    // ---- Screenshots ----------------------------------------------------------------------------------------

    @Test fun shotMini() {
        open()
        shot("edit_mini")
    }

    @Test fun shotMiniDark() {
        open(dark = true)
        shot("edit_mini_dark")
    }

    @Test fun shotCaptionFocused() {
        open()
        node("Caption on the card").performClick()
        node("Caption on the card").performTextInput("")
        shot("edit_caption_focused")
        keyboard(300)
        node("Caption on the card").assertIsDisplayed()
        shot("edit_caption_keyboard")
    }

    private fun keyboard(dp: Int) = compose.runOnUiThread {
        val px = (dp * compose.activity.resources.displayMetrics.density).toInt()
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.ime(), androidx.core.graphics.Insets.of(0, 0, 0, px))
            .setVisible(WindowInsetsCompat.Type.ime(), true)
            .build()
        ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, insets)
    }

    @Test fun shotNoir() {
        open { vm -> vm.applyLook(Scope.All, Looks.BuiltIn.first { it.id == "noir" }) }
        shot("edit_noir")
        node("Caption on the card").performClick()
        shot("edit_noir_focused")
    }

    @Test fun shotCrop() {
        open()
        tapDescribed("Photo, crop")
        shot("edit_crop")
    }

    @Test fun shotTicket() {
        open(before = { it.applyShape("ticket", Scope.All) })
        shot("edit_ticket")
    }

    @Test fun shotStrip() {
        open(3, 0) { it.applyShape("strip", Scope.All) }
        shot("edit_strip")
    }

    @Test fun shotContact() {
        open(9, 0) { it.applyShape("contact", Scope.All) }
        shot("edit_contact")
    }

    @Test fun shotOddShapes() {
        val vm = open(8, 1) { vm ->
            val ids = vm.cards.value.map { it.id }
            listOf(CardTemplate.FilmStrip to 3, CardTemplate.Bookmark to 1, CardTemplate.TradingCard to 1, CardTemplate.Postcard to 1)
                .forEachIndexed { i, (t, n) -> vm.applyShape(t.id, Scope.Cards(ids.drop(listOf(0, 3, 4, 5)[i]).take(n).toSet())) }
        }
        for (i in 0 until vm.cards.value.size.coerceAtMost(4)) {
            shot("edit_odd_${vm.cards.value[current(vm)].templateId}")
            next()
        }
    }

    private fun current(vm: SheetViewModel): Int {
        val node = compose.onNodeWithText(" of ${vm.cards.value.size}", substring = true).fetchSemanticsNode()
        val text = node.config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text
        return text.removePrefix("Card ").substringBefore(' ').toInt() - 1
    }

    private fun next() {
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.85f, height * 0.25f), Offset(width * 0.15f, height * 0.25f), 150) }
        settle()
    }

    @Test fun shotLookPanel() {
        open()
        tap("Look")
        shot("edit_look_panel")
        tap("Fine-tune")
        shot("edit_finetune")
    }

    @Test fun shotAirmail() {
        open { vm ->
            val c = vm.cards.value[3]
            vm.applyLook(Scope.All, Looks.BuiltIn.first { it.id == "airmail" })
            vm.setDate(c.id, c.date)
            vm.setPlace(c.id, c.location)
        }
        shot("edit_airmail")
        node("Caption on the card").performClick()
        shot("edit_airmail_focused")
    }
}
