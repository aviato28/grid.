package com.nbansal.grid.sheet

import com.nbansal.grid.filter.FilmFilter
import com.nbansal.grid.filter.FilterSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** A one-tap combination of card style and film filter. */
@Serializable
data class Look(val id: String, val name: String, val style: CardStyle, val filter: FilterSettings, val custom: Boolean = false)

object Looks {
    private fun film(f: FilmFilter) = FilterSettings().withFilter(f)

    private fun look(
        id: String, name: String, frame: FrameColor, font: CaptionFont, filter: FilterSettings,
        text: TextColor = TextColor.Ink, layout: FooterLayout? = null,
    ) = Look(id, name, CardStyle(font = font, textColor = text, frameColor = frame, layout = layout), filter)

    /** The defaults: "Auto" font and frame are handwriting on white, or the shape's own for novelty shapes. */
    val Classic = Look("classic", "Classic", CardStyle(), FilterSettings())

    val BuiltIn: List<Look> = listOf(
        Classic,
        look("summer98", "Summer ’98", FrameColor.White, CaptionFont.Pencil, film(FilmFilter.Gold), TextColor.PenBlue, FooterLayout.FilmStamp),
        look("noir", "Noir", FrameColor.Black, CaptionFont.Typewriter, film(FilmFilter.TriX), TextColor.White),
        look("love", "Love letter", FrameColor.Blush, CaptionFont.Script, film(FilmFilter.Portrait)),
        look("airmail", "Airmail", FrameColor.Cream, CaptionFont.Mono, film(FilmFilter.Instant), layout = FooterLayout.CaptionDateLocation),
        // The least saturated colour stock at half strength, without its light leak.
        look("gallery", "Gallery", FrameColor.White, CaptionFont.Serif, FilterSettings(FilmFilter.Expired.id, 0.5f)),
        look("garden", "Garden", FrameColor.Sage, CaptionFont.Pencil, film(FilmFilter.Superia), TextColor.Pencil),
        look("bluehour", "Blue hour", FrameColor.Sky, CaptionFont.Handwritten, film(FilmFilter.Tungsten), TextColor.PenBlue),
    )
}

/** The user's own looks, as JSON in one file, written atomically. */
class LookStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(Look.serializer())

    fun load(): List<Look> = runCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyList())

    fun save(looks: List<Look>) {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(json.encodeToString(serializer, looks))
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}
