package com.nbansal.grid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nbansal.grid.sheet.MAX_LOOK_NAME
import com.nbansal.grid.sheet.Scope
import com.nbansal.grid.sheet.SheetState
import com.nbansal.grid.sheet.SheetViewModel
import com.nbansal.grid.ui.theme.GridTheme

private enum class FineTab(val label: String) { Text("Text"), Frame("Frame"), Film("Film"), Layout("Layout") }

/**
 * Every style and film option for [scope], as a panel to put at the bottom of a screen (see [SheetPanel]).
 * Changes are applied to the view model as they are made.
 */
@Composable
fun FineTuneSheet(vm: SheetViewModel, scope: Scope, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val colors = GridTheme.colors
    val cards by vm.cards.collectAsStateWithLifecycle()
    val sheetStyle by vm.style.collectAsStateWithLifecycle()
    val sheetFilter by vm.filter.collectAsStateWithLifecycle()
    val looks by vm.looks.collectAsStateWithLifecycle()
    val state = SheetState(cards, sheetStyle, sheetFilter)
    var tab by rememberSaveable { mutableStateOf(FineTab.Text) }
    var naming by remember { mutableStateOf(false) }
    val look = state.matchingLook(scope, looks)?.name ?: "Custom"
    val style = state.effectiveStyle(scope)
    val onStyle: StyleChange = { vm.updateStyle(scope, transform = it) }

    SheetPanel("Fine-tune", "$look · ${scopeLabel(scope, cards)}", onDismiss, modifier.height(windowFraction(0.57f))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 4.dp)) {
            for (t in FineTab.entries) {
                val sel = t == tab
                Column(
                    Modifier.selectable(sel, role = Role.Tab) { tab = t }.heightIn(min = 48.dp).padding(horizontal = 12.dp).width(IntrinsicSize.Max),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        t.label, Modifier.padding(top = 14.dp, bottom = 10.dp), fontSize = 15.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                        color = if (sel) MaterialTheme.colorScheme.onSurface else colors.muted,
                    )
                    Box(Modifier.height(2.dp).fillMaxWidth().background(if (sel) MaterialTheme.colorScheme.onSurface else Color.Transparent))
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = colors.line)
        // One scroll position per tab.
        val scroll = androidx.compose.runtime.key(tab) { rememberScrollState() }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 8.dp)) {
            when (tab) {
                FineTab.Text -> TextControls(style, onStyle)
                FineTab.Frame -> FrameControls(style, onStyle)
                FineTab.Film -> FilterControls(
                    state.effectiveFilter(scope),
                    state.targets(scope).firstNotNullOfOrNull { c -> c.filledSlots.firstOrNull()?.uri },
                    vm.photos,
                ) { key, f -> vm.updateFilter(scope, key, f) }
                FineTab.Layout -> LayoutControls(style, onStyle)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Reset look", Modifier.weight(0.42f)) { vm.resetLook(scope) }
            PillButton("Save as my look", Modifier.weight(0.58f), filled = true) { naming = true }
        }
    }
    if (naming) NameDialog("Save as my look", "", { naming = false }, MAX_LOOK_NAME) { vm.saveLook(it, scope); naming = false }
}
