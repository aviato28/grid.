package com.nbansal.grid.sheet

import com.nbansal.grid.filter.FilterSettings

/** What a change applies to: the whole sheet, or some cards. */
sealed interface Scope {
    data object All : Scope
    data class Cards(val ids: Set<Long>) : Scope

    operator fun contains(id: Long): Boolean = this !is Cards || id in ids

    companion object {
        /** The selection when there is one, else everything. */
        fun of(selection: Set<Long>): Scope = if (selection.isEmpty()) All else Cards(selection)
    }
}

/** The undoable part of a sheet. */
data class SheetState(
    val cards: List<Card> = emptyList(),
    val style: CardStyle = CardStyle(),
    val filter: FilterSettings = FilterSettings(),
) {
    fun targets(scope: Scope): List<Card> = cards.filter { it.id in scope }

    /** All: the sheet style and every override, so other per-card differences survive. Cards: their overrides only. */
    fun updateStyle(scope: Scope, transform: (CardStyle) -> CardStyle): SheetState = when (scope) {
        Scope.All -> copy(
            style = transform(style),
            cards = cards.map { c -> c.styleOverride?.let { c.copy(styleOverride = transform(it)) } ?: c },
        )
        is Scope.Cards -> copy(cards = cards.map { if (it.id in scope) it.copy(styleOverride = transform(it.rawStyle(style))) else it })
    }

    fun updateFilter(scope: Scope, transform: (FilterSettings) -> FilterSettings): SheetState = when (scope) {
        Scope.All -> copy(
            filter = transform(filter),
            cards = cards.map { c -> c.filterOverride?.let { c.copy(filterOverride = transform(it)) } ?: c },
        )
        is Scope.Cards -> copy(cards = cards.map { if (it.id in scope) it.copy(filterOverride = transform(it.filterFor(filter))) else it })
    }

    /** The first target's value (still containing "Auto"), for showing in controls. */
    fun effectiveStyle(scope: Scope): CardStyle = targets(scope).firstOrNull()?.rawStyle(style) ?: style
    fun effectiveFilter(scope: Scope): FilterSettings = targets(scope).firstOrNull()?.filterFor(filter) ?: filter

    fun applyLook(scope: Scope, look: Look): SheetState = when (scope) {
        Scope.All -> SheetState(cards.map { it.copy(styleOverride = null, filterOverride = null) }, look.style, look.filter)
        is Scope.Cards -> copy(
            cards = cards.map { if (it.id in scope) it.copy(styleOverride = look.style, filterOverride = look.filter) else it },
        )
    }

    /** The first of [looks] that every target wears, or null. */
    fun matchingLook(scope: Scope, looks: List<Look>): Look? {
        val worn = targets(scope).map { it.rawStyle(style) to it.filterFor(filter) }.distinct()
            .ifEmpty { if (scope == Scope.All) listOf(style to filter) else emptyList() }
        val one = worn.singleOrNull() ?: return null
        return looks.firstOrNull { it.style == one.first && it.filter == one.second }
    }
}
