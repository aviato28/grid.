package com.nbansal.grid.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import android.os.Handler
import android.view.PixelCopy
import org.junit.Assert.assertEquals
import androidx.lifecycle.SavedStateHandle
import com.nbansal.grid.sheet.PhotoMeta
import com.nbansal.grid.sheet.SheetViewModel
import com.nbansal.grid.ui.theme.GridTheme
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

/**
 * Base of the screen tests: a phone of 390x844dp at density 2, a view model whose photos are painted by
 * [SamplePhotos], and [shot] to write what is on screen to app/build/screens/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
abstract class ScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    protected val app: Application = RuntimeEnvironment.getApplication()

    private val captions = listOf(
        "last light", "our usual", "long way up", "the boss", "day three", "2 am, awake", "just because",
        "are we there yet", "one year!",
    )

    /** A view model holding a sheet of [n] captioned photos, imported and ready. */
    protected fun sheetOf(n: Int): SheetViewModel {
        val vm = SheetViewModel(app, SavedStateHandle())
        var next = 0
        vm.importer = { _, dest ->
            dest.parentFile!!.mkdirs()
            FileOutputStream(dest).use { SamplePhotos.scene(next++).compress(Bitmap.CompressFormat.JPEG, 92, it) }
            true to PhotoMeta(LocalDate.of(2026, 8, 16), "Goa")
        }
        // ImageDecoder does not work under Robolectric.
        vm.loader.decoder = { uri, _, _ -> BitmapFactory.decodeFile(Uri.parse(uri).path) }
        vm.startNewSheet((1..n).map { Uri.parse("content://photos/$it") })
        compose.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.cards.value.all { c -> c.filledSlots.all { it.uri!!.startsWith("file://") } }
        }
        vm.setName("Our year")
        vm.cards.value.forEachIndexed { i, c -> vm.setCaption(c.id, captions[i % captions.size]) }
        return vm
    }

    protected fun show(dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { GridTheme(darkTheme = dark, content = content) }
        settle()
    }

    /** Waits for the renders and filters running off the main thread. */
    protected fun settle() {
        repeat(40) {
            compose.waitForIdle()
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        compose.waitForIdle()
    }

    /** Writes the screen to build/screens/[name].png. */
    protected fun shot(name: String) {
        settle()
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        // Not captureToImage(): its forced redraw never completes under Robolectric.
        val window = compose.activity.window
        val bitmap = Bitmap.createBitmap(window.decorView.width, window.decorView.height, Bitmap.Config.ARGB_8888)
        var result: Int? = null
        compose.runOnUiThread { PixelCopy.request(window, bitmap, { result = it }, Handler(Looper.getMainLooper())) }
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            result != null
        }
        assertEquals(PixelCopy.SUCCESS, result)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
