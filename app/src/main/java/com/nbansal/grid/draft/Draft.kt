package com.nbansal.grid.draft

import com.nbansal.grid.filter.FilterSettings
import com.nbansal.grid.sheet.Card
import com.nbansal.grid.sheet.CardStyle
import com.nbansal.grid.sheet.FooterLayout
import com.nbansal.grid.layout.CardTemplate
import com.nbansal.grid.sheet.Slot
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Files older than this are migrated on load. */
const val DRAFT_VERSION = 2

/** A saved sheet. On disk, photo uris are relative (`photos/<file>`); in memory they are absolute `file://` uris. */
@Serializable
data class Draft(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val cards: List<Card> = emptyList(),
    val sheetStyle: CardStyle = CardStyle(),
    val sheetFilter: FilterSettings = FilterSettings(),
    /** Unused since packing decides for itself; kept so old files read and re-save unchanged. */
    val groupByShape: Boolean = true,
    val version: Int = 1,
) {
    /**
     * Version 1 had no Auto layout and saved its default as CaptionOnly, so that becomes Auto. Tickets printed
     * their date and place whatever the layout, so they keep showing them.
     */
    fun migrated(): Draft {
        if (version >= DRAFT_VERSION) return this
        fun CardStyle.auto() = if (layout == FooterLayout.CaptionOnly) copy(layout = null) else this
        return copy(
            sheetStyle = sheetStyle.auto(),
            cards = cards.map { c ->
                val ticket = c.templateId == CardTemplate.Ticket.id
                c.copy(
                    styleOverride = c.styleOverride?.auto(),
                    showDate = c.showDate || ticket && c.date != null,
                    showPlace = c.showPlace || ticket && c.location.isNotBlank(),
                )
            },
            version = DRAFT_VERSION,
        )
    }

    /** Equality ignoring [updatedAt], to skip no-op saves. */
    fun sameContent(o: Draft) = copy(updatedAt = 0) == o.copy(updatedAt = 0)

    fun mapUris(f: (String) -> String): Draft =
        copy(cards = cards.map { c -> c.copy(slots = c.slots.map { s: Slot -> s.uri?.let { s.copy(uri = f(it)) } ?: s }) })
}

fun defaultDraftName(date: LocalDate): String =
    "Sheet · " + DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH).format(date)

/** "just now", "5 min ago", "2h ago", "3 days ago". */
fun timeAgo(nowMs: Long, thenMs: Long): String {
    val m = ((nowMs - thenMs) / 60_000).coerceAtLeast(0)
    return when {
        m < 1 -> "just now"
        m < 60 -> "$m min ago"
        m < 60 * 24 -> "${m / 60}h ago"
        m < 60 * 24 * 30 -> "${m / (60 * 24)}d ago"
        else -> "${m / (60 * 24 * 30)}mo ago"
    }
}

/** "today", "yesterday", "3 days ago", "last week": by calendar day in [zone]. */
fun dayAgo(nowMs: Long, thenMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay()
    val d = (day(nowMs) - day(thenMs)).coerceAtLeast(0)
    return when {
        d == 0L -> "today"
        d == 1L -> "yesterday"
        d < 7 -> "$d days ago"
        d < 14 -> "last week"
        d < 31 -> "${d / 7} weeks ago"
        d < 61 -> "last month"
        d < 365 -> "${d / 30} months ago"
        else -> "over a year ago"
    }
}
