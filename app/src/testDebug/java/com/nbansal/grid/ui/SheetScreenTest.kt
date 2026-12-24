package com.nbansal.grid.ui

import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.nbansal.grid.sheet.CaptionFont
import com.nbansal.grid.sheet.FrameColor
import com.nbansal.grid.sheet.Looks
import com.nbansal.grid.sheet.Scope
import com.nbansal.grid.sheet.SheetViewModel
import com.nbansal.grid.sheet.freeSpots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetScreenTest : ScreenTest() {
    private var edited: Int? = null

    private fun open(n: Int = 9, dark: Boolean = false): SheetViewModel {
        val vm = sheetOf(n)
        show(dark) { SheetScreen(vm, onBack = {}, onEdit = { edited = it }, onPrint = {}) }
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

    private fun card(n: Int) = compose.onNodeWithContentDescription("Card $n")

    private val noir = Looks.BuiltIn.first { it.id == "noir" }

    // ---- Behaviour ------------------------------------------------------------------------------------------

    @Test fun aLookWithNothingSelectedChangesEveryCardAndUndoReverts() {
        val vm = open()
        compose.onNodeWithText("Changes all 9 cards").assertIsDisplayed()
        tap("Noir")
        assertEquals(noir, vm.matchingLook(Scope.All))
        assertEquals(FrameColor.Black, vm.style.value.frameColor)
        assertTrue(vm.cards.value.all { it.styleOverride == null })
        tapDescribed("Undo")
        assertEquals(Looks.Classic, vm.matchingLook(Scope.All))
        tapDescribed("Redo")
        assertEquals(noir, vm.matchingLook(Scope.All))
    }

    @Test fun aLookWithTwoSelectedChangesOnlyThose() {
        val vm = open()
        tap("Select")
        compose.onNodeWithText("0 cards selected").assertIsDisplayed()
        compose.onNodeWithText("Tap cards to select them").assertIsDisplayed()
        compose.onNodeWithText("Duplicate").assertIsNotEnabled()
        card(1).performClick()
        card(3).performClick()
        compose.onNodeWithText("2 cards selected").assertIsDisplayed()
        tap("Noir")
        val ids = vm.cards.value.map { it.id }
        assertEquals(listOf(ids[0], ids[2]), vm.cards.value.filter { it.styleOverride == noir.style }.map { it.id })
        assertNull(vm.style.value.frameColor)
        assertNull(edited)
        tapDescribed("Stop selecting")
        compose.onNodeWithText("Select").assertIsDisplayed()
    }

    @Test fun tapEditsAndLongPressSelects() {
        val vm = open()
        card(5).performClick()
        compose.waitForIdle()
        assertEquals(4, edited)
        card(2).performTouchInput { longClick() }
        compose.waitForIdle()
        assertEquals(setOf(vm.cards.value[1].id), vm.selection.value)
        compose.onNodeWithText("1 card selected").assertIsDisplayed()
    }

    @Test fun draggingACardMovesItAsOneStep() {
        val vm = open()
        val ids = vm.cards.value.map { it.id }
        val from = card(1).fetchSemanticsNode().boundsInRoot.center
        val to = card(3).fetchSemanticsNode().boundsInRoot
        card(1).performTouchInput {
            down(center)
            advanceEventTime(800)
            // Past the middle of card 3, so the card lands after it.
            moveBy(androidx.compose.ui.geometry.Offset(to.center.x - from.x + to.width / 4, 0f))
            advanceEventTime(50)
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf(ids[1], ids[2], ids[0]) + ids.drop(3), vm.cards.value.map { it.id })
        assertTrue(vm.selection.value.isEmpty())
        vm.undo()
        assertEquals(ids, vm.cards.value.map { it.id })
    }

    @Test fun holdingACardAtTheEdgeFlipsThePage() {
        val vm = open(12)
        val first = vm.cards.value[0].id
        card(1).performTouchInput {
            down(center)
            advanceEventTime(800)
            moveBy(androidx.compose.ui.geometry.Offset(390.dp.toPx() - 8.dp.toPx() - card(1).fetchSemanticsNode().boundsInRoot.center.x, 0f))
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(700)
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        card(1).assertDoesNotExist()
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertTrue(vm.cards.value.indexOfFirst { it.id == first } >= 9)
    }

    @Test fun fineTuneChangesTheSelectionAndSavesALook() {
        val vm = open()
        card(1).performTouchInput { longClick() }
        compose.waitForIdle()
        tap("Fine-tune")
        compose.onNodeWithText("Classic · this card").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Auto"))).performScrollToIndex(6)
        compose.onNodeWithText("Serif").performClick()
        compose.waitForIdle()
        assertEquals(CaptionFont.Serif, vm.cards.value[0].styleOverride?.font)
        assertNull(vm.style.value.font)
        compose.onNodeWithText("Custom · this card").assertIsDisplayed()
        tap("Reset look")
        assertNull(vm.cards.value[0].styleOverride)
        tapDescribed("Close")
        compose.onNodeWithText("1 card selected").assertIsDisplayed()
    }

    @Test fun shapesApplyToTheWholeSheet() {
        val vm = open()
        tap("Shape")
        compose.onNodeWithText("Changes all 9 cards").assertIsDisplayed()
        compose.onNodeWithText("Square").performClick()
        compose.waitForIdle()
        assertTrue(vm.cards.value.all { it.templateId == "square" })
    }

    @Test fun repeatingAFavouriteFillsAFreeSpot() {
        val vm = open(3)
        compose.onNodeWithText("6 free spots").assertIsDisplayed()
        tap("Repeat favourites")
        tapDescribed("Card 2, 1 of them")
        assertEquals(listOf(1, 2, 1), vm.cards.value.map { it.copies })
        assertEquals(5, freeSpots(vm.cards.value))
        compose.onNodeWithText("5 free spots left").assertIsDisplayed()
        tapDescribed("More copies")
        assertEquals(listOf(2, 2, 2), vm.cards.value.map { it.copies })
    }

    // ---- Screenshots ----------------------------------------------------------------------------------------

    @Test fun shotPageLight() {
        open()
        shot("page_light")
    }

    @Test fun shotPageDark() {
        open(dark = true)
        shot("page_dark")
    }

    @Test fun shotSelected() {
        open()
        tap("Select")
        for (n in listOf(1, 5, 6)) card(n).performClick()
        shot("page_selected_3")
        for (n in listOf(1, 5, 6)) card(n).performClick()
        shot("page_selected_0")
    }

    @Test fun shotFreeSpots() {
        open(3)
        shot("page_free_spots")
    }

    @Test fun shotTwoPages() {
        open(12)
        shot("page_two_pages")
    }

    @Test fun shotDrag() {
        open()
        card(1).performTouchInput {
            down(center)
            advanceEventTime(800)
            moveBy(androidx.compose.ui.geometry.Offset(width * 1.6f, height * 0.9f))
        }
        shot("page_drag")
        card(1).performTouchInput { up() }
    }

    @Test fun shotFineTune() {
        val vm = open()
        vm.applyLook(Scope.All, Looks.BuiltIn.first { it.id == "summer98" })
        tap("Fine-tune")
        shot("finetune_text")
        tap("Frame")
        shot("finetune_frame")
        tap("Film")
        shot("finetune_film")
        tap("Layout")
        shot("finetune_layout")
    }

    @Test fun shotFineTuneDark() {
        open(dark = true)
        tap("Fine-tune")
        shot("finetune_text_dark")
    }

    @Test fun shotShapes() {
        open()
        tap("Shape")
        shot("shapes")
        tap("More shapes")
        compose.onNodeWithText("Film strip").performScrollTo()
        shot("shapes_more")
        compose.onNodeWithText("Contact sheet").performScrollTo()
        shot("shapes_more_end")
    }

    @Test fun shotCopies() {
        open()
        tap("Select")
        card(1).performClick()
        tap("Copies")
        shot("copies")
    }

    @Test fun shotRepeat() {
        open(3)
        tap("Repeat favourites")
        tapDescribed("Card 2, 1 of them")
        shot("repeat_favourites")
    }
}
