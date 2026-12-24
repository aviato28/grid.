package com.nbansal.grid.sheet

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import com.nbansal.grid.layout.CardTemplate
import com.nbansal.grid.render.exportCardJpeg
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.Duration
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SheetViewModelTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private var now = 0L
    private val date = LocalDate.of(2026, 11, 15)

    private fun waitFor(done: () -> Boolean) {
        repeat(2000) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(5)
        }
        throw AssertionError("timed out")
    }

    private fun <T> await(block: suspend () -> T): T {
        val d = CoroutineScope(Dispatchers.Main).async { block() }
        waitFor { d.isCompleted }
        return d.getCompleted()
    }

    private fun photo(file: File): File {
        file.parentFile!!.mkdirs()
        val b = Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        FileOutputStream(file).use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return file
    }

    private fun model(handle: SavedStateHandle = SavedStateHandle()) = SheetViewModel(app, handle).also { vm ->
        vm.clock = { now }
        vm.importer = { _, dest -> photo(dest); true to PhotoMeta(date, "Rome") }
    }

    private fun uris(n: Int) = (1..n).map { Uri.parse("content://photos/$it") }

    private fun imported(vm: SheetViewModel) =
        waitFor { vm.cards.value.all { c -> c.filledSlots.all { it.uri!!.startsWith("file://") } } }

    /** A new sheet of [n] imported photos. */
    private fun sheet(n: Int = 3, handle: SavedStateHandle = SavedStateHandle()): SheetViewModel =
        model(handle).also { it.startNewSheet(uris(n)); imported(it) }

    private fun later() { now += 5000 }

    @Test fun importIsNotAStepAndUndoNeverBringsBackContentUris() {
        val vm = model()
        val gate = CompletableDeferred<Unit>()
        val copy = vm.importer
        vm.importer = { u, dest -> gate.await(); copy(u, dest) }
        vm.startNewSheet(uris(2))
        val id = vm.cards.value[0].id
        vm.setCaption(id, "early") // while the import is still running
        assertTrue(vm.cards.value[0].slots[0].uri!!.startsWith("content:"))
        gate.complete(Unit)
        imported(vm)
        assertEquals(date, vm.cards.value[0].date)
        assertEquals("Rome", vm.cards.value[0].location)
        vm.undo()
        assertFalse("only the caption was a step", vm.canUndo.value)
        assertEquals("", vm.cards.value[0].caption)
        assertTrue(vm.cards.value.all { it.slots[0].uri!!.startsWith("file://") })
        assertEquals(date, vm.cards.value[0].date)
        assertTrue(vm.canRedo.value)
        vm.redo()
        assertEquals("early", vm.cards.value[0].caption)

        later()
        vm.addPhotos(uris(1))
        imported(vm)
        assertEquals(3, vm.cards.value.size)
        vm.undo()
        assertEquals(2, vm.cards.value.size)
        vm.redo()
        assertTrue(vm.cards.value[2].slots[0].uri!!.startsWith("file://"))
    }

    @Test fun typingCoalescesAndOpeningClearsHistory() {
        val vm = sheet(1)
        val id = vm.cards.value[0].id
        for (t in listOf("h", "he", "hey")) { vm.setCaption(id, t); now += 300 }
        later()
        vm.setCrop(id, 0, 2f, 0f, 0f)
        vm.updateStyle(Scope.All) { it.copy(font = CaptionFont.Mono) }
        vm.undo()
        assertNull(vm.style.value.font)
        vm.undo()
        assertEquals(1f, vm.cards.value[0].slots[0].zoom)
        vm.undo()
        assertEquals("", vm.cards.value[0].caption)
        assertFalse(vm.canUndo.value)
        vm.redo()
        await { vm.openDraft(vm.openId.value!!) }
        assertFalse(vm.canUndo.value || vm.canRedo.value)
        assertEquals("hey", vm.cards.value[0].caption)
    }

    @Test fun dateAndPlaceFlagsFollowTheUser() {
        val vm = sheet(1)
        fun card() = vm.cards.value[0]
        assertFalse(card().showDate)
        vm.setDate(card().id, card().date)
        vm.setPlace(card().id, "Pune")
        assertTrue(card().showDate && card().showPlace)
        vm.setDate(card().id, null)
        vm.setPlace(card().id, null)
        assertFalse(card().showDate || card().showPlace)
        assertEquals("kept as suggestions under Auto", date, card().date)
        assertEquals("Pune", card().location)
        vm.updateStyle(Scope.All) { it.copy(layout = FooterLayout.CaptionDateLocation) }
        vm.setDate(card().id, null)
        assertNull("an explicit layout needs it gone", card().date)
    }

    @Test fun replacingAPhotoIsOneStep() {
        val vm = sheet(1)
        val before = vm.cards.value[0].slots[0].uri
        val job = vm.replacePhoto(vm.cards.value[0].id, 0, Uri.parse("content://photos/9"))
        waitFor { job.isCompleted }
        val after = vm.cards.value[0].slots[0].uri
        assertTrue(after!!.startsWith("file://") && after != before)
        vm.undo()
        assertEquals(before, vm.cards.value[0].slots[0].uri)
        assertTrue("the replaced file is still there for redo", File(Uri.parse(after).path!!).exists())
    }

    @Test fun theOpenDraftComesBackAfterProcessDeath() {
        val handle = SavedStateHandle()
        val vm = sheet(2, handle)
        vm.setCaption(vm.cards.value[0].id, "kept")
        vm.addCopy(setOf(vm.cards.value[1].id))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)) // autosave
        await { vm.saveIfChanged() }

        val again = model(SavedStateHandle(mapOf("draftId" to handle.get<String>("draftId"))))
        assertTrue(again.loading.value)
        waitFor { !again.loading.value }
        assertEquals(vm.openId.value, again.openId.value)
        assertEquals(vm.cards.value, again.cards.value)

        val gone = model(SavedStateHandle(mapOf("draftId" to "missing")))
        waitFor { !gone.loading.value }
        assertNull(gone.openId.value)
    }

    /** Robolectric cannot run ImageDecoder, so the photo is handed to the renderer directly. */
    @Test fun cardImageIsAHighResolutionJpegWithoutMarks() {
        val vm = sheet(1)
        val card = vm.cards.value[0]
        val dir = File(app.cacheDir, "exports")
        var asked = 0f
        val file = await {
            exportCardJpeg(vm.renderer, dir, card, CardStyle()) { _, ppm ->
                asked = ppm
                Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
            }
        }
        assertTrue("photos are asked for at print resolution or better", asked >= 600f / 25.4f)
        val b = BitmapFactory.decodeFile(file.path)
        assertEquals(1275, b.width) // 54 mm at 600 px per inch
        assertEquals(2031, b.height)
        val photo = b.getPixel(b.width / 2, b.height / 3)
        assertTrue(Color.red(photo) > 200 && Color.green(photo) < 60)
        assertTrue(Color.green(b.getPixel(3, b.height - 3)) > 240) // white frame to the very corner
        val contact = await { vm.exportCardImage(Card(7, "contact", emptySlots(CardTemplate.ContactSheet))) }
        assertEquals("exports", contact.parentFile!!.name)
        assertEquals(4000, BitmapFactory.decodeFile(contact.path).height)
    }

    @Test fun selectingDuplicatingAndRemovingAreUndoable() {
        val vm = sheet(3)
        val (a, b) = vm.cards.value.map { it.id }
        vm.startSelecting()
        assertTrue(vm.selecting.value)
        assertEquals(Scope.All, vm.currentScope)
        vm.toggleSelect(a)
        vm.toggleSelect(a)
        assertTrue("on with nothing selected", vm.selecting.value && vm.selection.value.isEmpty())
        vm.toggleSelect(b)
        vm.duplicateSelected()
        assertEquals(4, vm.cards.value.size)
        assertEquals(vm.cards.value[1].slots, vm.cards.value[2].slots)
        assertEquals(4, vm.cards.value.map { it.id }.distinct().size)
        later()
        vm.removeSelected()
        assertEquals(3, vm.cards.value.size)
        assertTrue(vm.selection.value.isEmpty())
        vm.remove(vm.cards.value.map { it.id }.toSet())
        assertTrue(vm.cards.value.isEmpty())
        assertFalse(vm.selecting.value)
        vm.undo()
        vm.undo()
        vm.undo()
        assertEquals(3, vm.cards.value.size)
        vm.selectAll()
        vm.setCopies(vm.currentScope, 5)
        assertEquals(15, expandCopies(vm.cards.value).size)
        vm.stopSelecting()
        assertFalse(vm.selecting.value)
    }

    @Test fun customLooksAreSavedAppliedAndDeleted() {
        val vm = sheet(2)
        assertEquals(Looks.Classic, vm.matchingLook(Scope.All))
        vm.updateStyle(Scope.All) { it.copy(font = CaptionFont.Marker) }
        assertNull(vm.matchingLook(Scope.All))
        assertNull(vm.saveLook("  "))
        val mine = vm.saveLook(" Mine ")!!
        assertEquals("Mine", mine.name)
        assertEquals(mine, vm.matchingLook(Scope.All))
        assertEquals(mine, model().looks.value.last())
        vm.applyLook(Scope.All, Looks.BuiltIn[2])
        vm.undo()
        assertNotNull(vm.matchingLook(Scope.All))
        vm.deleteLook(mine.id)
        assertEquals(Looks.BuiltIn, vm.looks.value)
        assertEquals(Looks.BuiltIn, model().looks.value)
    }
}
