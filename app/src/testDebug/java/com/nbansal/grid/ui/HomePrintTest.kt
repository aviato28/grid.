package com.nbansal.grid.ui

import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import com.nbansal.grid.render.PdfExporter
import com.nbansal.grid.sheet.Looks
import com.nbansal.grid.sheet.Scope
import com.nbansal.grid.sheet.SheetViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HomePrintTest : ScreenTest() {
    private var opened: String? = null
    private var checks = 0
    private var picks = 0

    /** Waits for [condition] while running the main thread. */
    private fun until(condition: () -> Boolean) = compose.waitUntil(10_000) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        condition()
    }

    private fun save(vm: SheetViewModel) {
        var done = false
        kotlinx.coroutines.MainScope().launch { vm.saveIfChanged(); done = true }
        until { done }
    }

    // ---- Home -----------------------------------------------------------------------------------------------

    /** Saved sheets, oldest first. */
    private fun desk(vararg sheets: Pair<String, String?>): SheetViewModel {
        lateinit var vm: SheetViewModel
        for ((name, look) in sheets) {
            vm = sheetOf(9)
            vm.setName(name)
            look?.let { id -> vm.applyLook(Scope.All, Looks.BuiltIn.first { it.id == id }) }
            save(vm)
            Thread.sleep(5)
        }
        return vm
    }

    private fun home(vm: SheetViewModel, dark: Boolean = false) =
        show(dark) { HomeScreen(vm, checking = false, onNewSheet = { picks++ }, onOpenDraft = { opened = it }, onCheckForUpdates = { checks++ }) }

    private fun three() = desk("For Mum" to "love", "Night walks" to "noir", "Our year" to null)

    @Test fun tapOpensASheetAndPlusStartsOne() {
        val vm = desk("Our year" to null)
        home(vm)
        compose.onNodeWithText("9 cards · today").assertIsDisplayed()
        compose.onNodeWithText("Our year").performClick()
        compose.waitForIdle()
        assertEquals(vm.openId.value, opened)
        compose.onNodeWithContentDescription("New page").performClick()
        assertEquals(1, picks)
    }

    @Test fun theMenuChecksForUpdatesAndShowsTheVersion() {
        home(desk("Our year" to null))
        compose.onNodeWithContentDescription("Menu").performClick()
        compose.onNodeWithText("Version ${com.nbansal.grid.BuildConfig.VERSION_NAME}").assertIsDisplayed()
        compose.onNodeWithText("Check for updates").performClick()
        assertEquals(1, checks)
    }

    @Test fun longPressRenames() {
        val vm = desk("Our year" to null)
        home(vm)
        compose.onNodeWithText("Our year").performTouchInput { longClick() }
        compose.onNodeWithText("Rename").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Summer")
        compose.onNodeWithText("Save").performClick()
        until { vm.drafts.value.single().name == "Summer" }
    }

    @Test fun deleteAsksFirst() {
        val vm = desk("Our year" to null)
        home(vm)
        compose.onNodeWithContentDescription("More options for Our year").performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.onNodeWithText("Delete “Our year”?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        assertEquals(1, vm.drafts.value.size)
        compose.onNodeWithContentDescription("More options for Our year").performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.onNodeWithText("Delete").performClick()
        until { vm.drafts.value.isEmpty() }
        compose.onNodeWithText("Pick a few photos to make your first page").assertIsDisplayed()
    }

    @Test fun tiltsDependOnlyOnTheSheet() {
        val ids = (1..40).map { "draft-$it" }
        assertEquals(ids.map(::deskTilt), ids.map(::deskTilt))
        assertTrue(ids.map(::deskTilt).all { kotlin.math.abs(it) in 1.5f..3f })
        assertTrue(ids.map(::deskTilt).any { it > 0 } && ids.map(::deskTilt).any { it < 0 })
    }

    @Test fun shotHomeLight() {
        home(three())
        shot("home_light")
    }

    @Test fun shotHomeDark() {
        home(three(), dark = true)
        shot("home_dark")
    }

    @Test fun shotHomeEmpty() {
        home(SheetViewModel(app, androidx.lifecycle.SavedStateHandle()))
        shot("home_empty")
    }

    @Test fun shotHomeMany() {
        val last = "The very first one, with a name far too long to fit"
        home(desk(last to "gallery", "Two" to "noir", "Three" to "love", "Four" to null, "Five" to "airmail", "Six" to null))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(last))
        compose.onNode(hasScrollToNodeAction()).performTouchInput { repeat(3) { swipeUp() } }
        shot("home_many")
        val name = compose.onNodeWithText(last).fetchSemanticsNode().boundsInRoot
        val plus = compose.onNodeWithContentDescription("New page").fetchSemanticsNode().boundsInRoot
        assertTrue(name.bottom <= plus.top)
    }

    // ---- Print ----------------------------------------------------------------------------------------------

    private val gate = CompletableDeferred<Unit>()
    private var exports = 0

    private fun print(n: Int, ready: Boolean, dark: Boolean = false): SheetViewModel {
        val vm = sheetOf(n)
        vm.exporter = { _, dir, progress ->
            exports++
            progress(1, 1)
            gate.await()
            dir.mkdirs()
            PdfExporter.Result(File(dir, "Grid-test.pdf").apply { writeText("pdf") }, 1)
        }
        if (ready) gate.complete(Unit)
        show(dark) { PrintScreen(vm, onBack = {}) }
        return vm
    }

    @Test fun buttonsWaitForThePdf() {
        print(9, ready = false)
        compose.onNodeWithText("Making the PDF…").assertIsNotEnabled()
        compose.onNodeWithText("Save the PDF").assertIsNotEnabled()
        gate.complete(Unit)
        settle()
        compose.onNodeWithText("Send to the print shop").assertIsEnabled()
        compose.onNodeWithText("Save the PDF").assertIsEnabled()
        assertEquals(1, exports)
    }

    @Test fun theMessageFollowsThePageCountUntilEdited() {
        val vm = print(9, ready = true)
        compose.onNodeWithText("1 page, 9 cards").assertIsDisplayed()
        compose.onNodeWithText("A4, no free spots").assertIsDisplayed()
        compose.onNodeWithText(defaultPrintMessage(1)).assertIsDisplayed()
        assertTrue(defaultPrintMessage(1).contains("1 page on"))
        vm.addCopy(setOf(vm.cards.value[0].id))
        settle()
        compose.onNodeWithText("2 pages, 10 cards").assertIsDisplayed()
        compose.onNodeWithText("A4, 8 free spots").assertIsDisplayed()
        compose.onNodeWithText(defaultPrintMessage(2)).assertExists()
        assertEquals("the PDF is made again when the sheet changes", 2, exports)
        compose.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("Matte, please")
        vm.undo()
        settle()
        compose.onNodeWithText("Matte, please").assertExists()
    }

    @Test fun aFailedPdfCanBeRetried() {
        val vm = sheetOf(3)
        var fail = true
        vm.exporter = { _, dir, _ ->
            if (fail) error("disk full")
            dir.mkdirs()
            PdfExporter.Result(File(dir, "Grid-test.pdf").apply { writeText("pdf") }, 1)
        }
        show { PrintScreen(vm, onBack = {}) }
        compose.onNodeWithText("Save the PDF").assertIsNotEnabled()
        compose.onNodeWithText("A4, 6 free spots").assertIsDisplayed()
        fail = false
        compose.onNodeWithText("Try again").performClick()
        settle()
        compose.onNodeWithText("Send to the print shop").assertIsEnabled()
    }

    @Test fun shotPrintReady() {
        print(9, ready = true).also { vm -> vm.setCopies(Scope.All, 2) }
        shot("print_ready")
    }

    @Test fun shotPrintReadyDark() {
        print(9, ready = true, dark = true)
        shot("print_ready_dark")
    }

    @Test fun shotPrintRendering() {
        print(9, ready = false)
        shot("print_rendering")
    }

    @Test fun shotPrintThreePages() {
        print(21, ready = true)
        shot("print_three_pages")
    }

    @Test @org.robolectric.annotation.Config(fontScale = 1.3f) fun shotLargeText() {
        print(9, ready = true)
        shot("print_large_text")
    }

    @Test @org.robolectric.annotation.Config(fontScale = 1.3f) fun shotHomeLargeText() {
        home(three())
        shot("home_large_text")
    }

    // ---- Developing -----------------------------------------------------------------------------------------

    private fun page(vm: SheetViewModel) = show { SheetScreen(vm, onBack = {}, onEdit = {}, onPrint = {}) }

    @Test fun newCardsDevelopOnce() {
        val vm = sheetOf(3)
        assertEquals(vm.cards.value.map { it.id }.toSet(), vm.fresh.value)
        page(vm)
        assertTrue(vm.fresh.value.isEmpty())
    }

    @Test fun cardsOnALaterPageDevelopWhenItIsShown() {
        val vm = sheetOf(12)
        page(vm)
        assertEquals(vm.cards.value.drop(9).map { it.id }.toSet(), vm.fresh.value)
    }

    @Test fun undoAndOpeningASheetDoNotDevelop() {
        val vm = sheetOf(3)
        save(vm)
        var opened = false
        kotlinx.coroutines.MainScope().launch { opened = vm.openDraft(vm.openId.value!!) }
        until { opened }
        assertTrue(vm.fresh.value.isEmpty())
        vm.addPhotos(listOf(android.net.Uri.parse("content://photos/9")))
        assertEquals(1, vm.fresh.value.size)
        vm.undo()
        vm.redo()
        assertTrue(vm.fresh.value.isEmpty())
    }

    @Test fun developingIsSkippedWithAnimationsOff() {
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val vm = sheetOf(3)
        compose.mainClock.autoAdvance = false
        page(vm)
        compose.mainClock.advanceTimeByFrame()
        assertTrue(vm.fresh.value.isEmpty())
    }

    @Test fun shotDevelop() {
        val vm = sheetOf(9)
        compose.mainClock.autoAdvance = false
        show { SheetScreen(vm, onBack = {}, onEdit = {}, onPrint = {}) }
        // Frame by frame until the page is rendered and the cards are taken to develop.
        until {
            compose.mainClock.advanceTimeByFrame()
            Thread.sleep(20)
            vm.fresh.value.isEmpty()
        }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        shot("develop_start")
        compose.mainClock.advanceTimeBy(1700)
        shot("develop_mid")
        compose.mainClock.advanceTimeBy(2000)
        shot("develop_end")
    }
}
