package com.nbansal.grid.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.nbansal.grid.sheet.Card
import com.nbansal.grid.sheet.CardStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val CARD_PX_PER_MM = 600f / 25.4f
private const val CARD_MAX_PX = 4000f
private const val CARD_QUALITY = 92

/**
 * One card alone, without crop marks, as a JPEG at about 600 px per inch (longest side at most 4000 px).
 * [photo] supplies each window's filtered bitmap for the given resolution; they are recycled here.
 */
suspend fun exportCardJpeg(
    renderer: SheetRenderer, exportDir: File, card: Card, sheetStyle: CardStyle, ordinal: Int = 1,
    photo: suspend (slot: Int, pxPerMm: Float) -> Bitmap?,
): File {
    val t = card.template
    val ppm = minOf(CARD_PX_PER_MM, CARD_MAX_PX / maxOf(t.cardWidthMm, t.cardHeightMm))
    val bitmaps = card.slots.indices.map { photo(it, ppm * 1.3f) } // 1.3x zoom headroom
    return withContext(Dispatchers.IO) {
        val bmp = Bitmap.createBitmap((t.cardWidthMm * ppm).toInt(), (t.cardHeightMm * ppm).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE) // behind rounded corners
        canvas.scale(ppm, ppm)
        renderer.drawCard(canvas, card, sheetStyle, bitmaps, ordinal, preview = false)
        bitmaps.forEach { it?.recycle() }
        exportDir.mkdirs()
        val file = File(exportDir, "Grid-card-${card.id}.jpg")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, CARD_QUALITY, it) }
        bmp.recycle()
        file
    }
}
