package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyCardAction
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyRule
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhySwitch
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.SettingsCard
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.model.Customisation
import com.daffyderp.rhylotic.core.model.SwipeAction
import com.daffyderp.rhylotic.core.model.UserSettings
import com.daffyderp.rhylotic.core.model.arrangeBy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ The hooks the app provides

/** What swiping a note card does, each way (Settings → Customise). The app provides the stored choice. */
@Immutable
data class SwipeActions(val right: SwipeAction = SwipeAction.PIN, val left: SwipeAction = SwipeAction.TRASH)

val LocalSwipeActions = staticCompositionLocalOf { SwipeActions() }

/** The dock's places, left to right. The app provides the stored order; previews get the usual one. */
val LocalDockOrder = staticCompositionLocalOf { Place.entries.toList() }

/** [order] (place names) applied to the dock's places: anything it misses follows in the usual order. */
fun dockOrder(order: List<String>): List<Place> = arrangeBy(Place.entries.toList(), order) { it.name }

/**
 * A tool the editor toolbar can show. The list of tools is data: whatever [editorToolCatalog]
 * returns (today the editor's [ToolbarAction]s) appears in Settings → Customise, so a tool added
 * to the editor shows up there by itself, at the end and visible, until the person moves it.
 */
@Immutable
data class ToolSpec(val id: String, val label: String, val icon: ImageVector?, val glyph: String? = null)

/** Every tool the editor offers, in its own order. */
fun editorToolCatalog(): List<ToolSpec> = ToolbarAction.entries.map { ToolSpec(it.name, it.label, it.icon, it.glyph) }

/**
 * The editor toolbar as the person arranged it: the hook the editor reads. Use [arrange] on the
 * editor's own tools (by their id) to get the ones to show, in order:
 *
 *     val tools = LocalToolbarLayout.current.arrange(ToolbarAction.entries) { it.name }
 */
@Immutable
data class ToolbarLayout(val order: List<String> = emptyList(), val hidden: Set<String> = emptySet()) {
    /** [all] in the chosen order, without the hidden ones; tools the order doesn't know follow in their own order. */
    fun <T> arrange(all: List<T>, id: (T) -> String): List<T> = arrangeBy(all, order, id).filter { id(it) !in hidden }

    /** Every tool in the chosen order, hidden ones included (for the Customise screen). */
    fun <T> ordered(all: List<T>, id: (T) -> String): List<T> = arrangeBy(all, order, id)
}

val LocalToolbarLayout = staticCompositionLocalOf { ToolbarLayout() }

/** The hooks from the stored [Customisation], for the app to provide at its root. */
fun Customisation.swipeActions() = SwipeActions(right = swipeRight, left = swipeLeft)
fun Customisation.toolbarLayout() = ToolbarLayout(toolbarOrder, toolbarHidden)

// ------------------------------------------------------------------ Settings → Customise

/** Settings → Customise: swipes, the dock's order and the editor toolbar, stored as soon as they change. */
@Composable
fun CustomiseScreen(onBack: () -> Unit) {
    val data = dataContainer()
    val settings by data.settings.settings.collectAsState(initial = UserSettings())
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    CustomiseContent(
        custom = settings.custom,
        onBack = onBack,
        onSwipe = { right, left -> scope.launch { data.settings.setSwipe(right, left) } },
        onDock = { order -> scope.launch { data.settings.setDockOrder(order) } },
        onToolbar = { order, hidden -> scope.launch { data.settings.setToolbar(order, hidden) } },
    )
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CustomiseContent(
    custom: Customisation,
    onBack: () -> Unit = {},
    onSwipe: (right: SwipeAction?, left: SwipeAction?) -> Unit = { _, _ -> },
    onDock: (List<String>) -> Unit = {},
    onToolbar: (order: List<String>, hidden: Set<String>) -> Unit = { _, _ -> },
    tools: List<ToolSpec> = editorToolCatalog(),
) {
    val s = Rhy.spacing
    RhyScaffold(
        topBar = {
            RhyTopBar(
                title = { Text("Customise") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(RhyIcons.Back, contentDescription = "Back") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).testTag("customise")
                .padding(horizontal = s.gutter).padding(top = s.xs, bottom = s.xxl),
            verticalArrangement = Arrangement.spacedBy(s.xl),
        ) {
            SwipeCard(custom, onSwipe)
            DockCard(dockOrder(custom.dockOrder), onDock)
            ToolbarCard(tools, ToolbarLayout(custom.toolbarOrder, custom.toolbarHidden), onToolbar)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwipeCard(custom: Customisation, onSwipe: (SwipeAction?, SwipeAction?) -> Unit) {
    val p = Rhy.palette
    SettingsCard("Swipe on a note") {
        Text("What a quick swipe across a note in the list does. Trashing always offers Undo; Move opens the folder list on the note.", style = Rhy.type.caption, color = p.inkSoft)
        for ((title, value, set) in listOf(
            Triple("Swipe right", custom.swipeRight) { a: SwipeAction -> onSwipe(a, null) },
            Triple("Swipe left", custom.swipeLeft) { a: SwipeAction -> onSwipe(null, a) },
        )) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp).semantics { heading() })
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm), modifier = Modifier.testTag("swipe-${if (title.endsWith("right")) "right" else "left"}")) {
                SwipeAction.entries.forEach { a ->
                    RhyChip(selected = a == value, onClick = { set(a) }, label = { Text(a.short) })
                }
            }
        }
        // The two sides as the list will show them while a card is drawn aside.
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
            Box(Modifier.weight(1f).heightIn(min = 56.dp)) { SwipeBackground(androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd, armed = true, pinned = false, right = custom.swipeRight, left = custom.swipeLeft, inset = false) }
            Box(Modifier.weight(1f).heightIn(min = 56.dp)) { SwipeBackground(androidx.compose.material3.SwipeToDismissBoxValue.EndToStart, armed = true, pinned = false, right = custom.swipeRight, left = custom.swipeLeft, inset = false) }
        }
    }
}

@Composable
private fun DockCard(order: List<Place>, onDock: (List<String>) -> Unit) {
    val p = Rhy.palette
    SettingsCard("Dock") {
        Text("The order of the places along the bottom. New note always stays in the middle.", style = Rhy.type.caption, color = p.inkSoft)
        // The real dock, in the chosen order, as a preview (it doesn't go anywhere from here).
        androidx.compose.runtime.CompositionLocalProvider(LocalDockOrder provides order) {
            val said = "Preview of the dock: " + (order.take(2).map { it.label } + "New note" + order.drop(2).map { it.label }).joinToString(", ")
            Box(Modifier.fillMaxWidth().testTag("dock-preview").clip(RhyShapes.control).clearAndSetSemantics { contentDescription = said }) {
                PlacesDock(current = Place.Settings, onPlace = {}, primary = DockPrimary("New note", RhyIcons.Quill, onClick = {}), withInsets = false)
            }
        }
        order.forEachIndexed { i, place ->
            ReorderRow(
                title = place.label, icon = null, tag = "dock-row-${place.name}",
                canUp = i > 0, canDown = i < order.lastIndex, upLabel = "Move ${place.label} left", downLabel = "Move ${place.label} right",
                onUp = { onDock(order.toMutableList().apply { add(i - 1, removeAt(i)) }.map { it.name }) },
                onDown = { onDock(order.toMutableList().apply { add(i + 1, removeAt(i)) }.map { it.name }) },
                upIcon = RhyIcons.ChevronLeft, downIcon = RhyIcons.ChevronRight,
            )
        }
        if (order != Place.entries.toList()) RhyCardAction("Back to the usual order", onClick = { onDock(emptyList()) }, icon = RhyIcons.Restore)
    }
}

@Composable
private fun ToolbarCard(tools: List<ToolSpec>, layout: ToolbarLayout, onToolbar: (List<String>, Set<String>) -> Unit) {
    val p = Rhy.palette
    val ordered = layout.ordered(tools) { it.id }
    val shown = layout.arrange(tools) { it.id }
    SettingsCard("Editor toolbar") {
        Text("The formatting tools above the keyboard while you write: their order, and which ones show. Hidden tools come back here.", style = Rhy.type.caption, color = p.inkSoft)
        // The strip as it will look, in the chosen order.
        val scroll = rememberScrollState()
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).horizontalScroll(scroll).testTag("toolbar-preview"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (shown.isEmpty()) Text("Every tool is hidden.", style = Rhy.type.caption, color = p.inkSoft)
            shown.forEach { t ->
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    // Headings show their level set in small capitals ("H1"), as on the format bar itself.
                    if (t.icon != null) Icon(t.icon, contentDescription = t.label, tint = p.ink)
                    else Text(t.glyph.orEmpty(), style = Rhy.type.meta.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = p.ink, maxLines = 1, softWrap = false, modifier = Modifier.semantics { contentDescription = t.label })
                }
            }
        }
        RhyRule()
        ordered.forEachIndexed { i, t ->
            val hidden = t.id in layout.hidden
            ReorderRow(
                title = t.label, icon = t.icon, tag = "tool-row-${t.id}", dim = hidden,
                canUp = i > 0, canDown = i < ordered.lastIndex, upLabel = "Move ${t.label} up", downLabel = "Move ${t.label} down",
                onUp = { onToolbar(ordered.map { it.id }.toMutableList().apply { add(i - 1, removeAt(i)) }, layout.hidden) },
                onDown = { onToolbar(ordered.map { it.id }.toMutableList().apply { add(i + 1, removeAt(i)) }, layout.hidden) },
                trailing = {
                    RhySwitch(
                        checked = !hidden,
                        onCheckedChange = { on -> onToolbar(ordered.map { it.id }, if (on) layout.hidden - t.id else layout.hidden + t.id) },
                        modifier = Modifier.testTag("tool-shown-${t.id}").semantics { contentDescription = "Show ${t.label}" },
                    )
                },
            )
        }
        if (layout.order.isNotEmpty() || layout.hidden.isNotEmpty()) RhyCardAction("Back to the usual toolbar", onClick = { onToolbar(emptyList(), emptySet()) }, icon = RhyIcons.Restore)
    }
}

/** A row with its name, and two 48 dp buttons that move it one place earlier or later. */
@Composable
private fun ReorderRow(
    title: String,
    icon: ImageVector?,
    tag: String,
    canUp: Boolean,
    canDown: Boolean,
    upLabel: String,
    downLabel: String,
    onUp: () -> Unit,
    onDown: () -> Unit,
    dim: Boolean = false,
    upIcon: ImageVector = RhyIcons.ChevronUp,
    downIcon: ImageVector = RhyIcons.ChevronDown,
    trailing: (@Composable () -> Unit)? = null,
) {
    val p = Rhy.palette
    val name: @Composable (Modifier) -> Unit = { m ->
        Row(m, verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (dim) p.inkSoft else p.ink, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
            }
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (dim) p.inkSoft else p.ink)
        }
    }
    val controls: @Composable () -> Unit = {
        IconButton(onClick = onUp, enabled = canUp) { Icon(upIcon, contentDescription = upLabel, tint = if (canUp) p.ink else p.inkFaint.copy(alpha = 0.5f)) }
        IconButton(onClick = onDown, enabled = canDown) { Icon(downIcon, contentDescription = downLabel, tint = if (canDown) p.ink else p.inkFaint.copy(alpha = 0.5f)) }
        if (trailing != null) { Spacer(Modifier.width(4.dp)); trailing() }
    }
    // At large text the name gets the whole width and the buttons sit under it, so no name breaks mid-word.
    if (com.daffyderp.rhylotic.core.designsystem.largeText()) Column(Modifier.fillMaxWidth().testTag(tag)) {
        name(Modifier.fillMaxWidth().padding(top = 6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { controls() }
    } else Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        name(Modifier.weight(1f))
        controls()
    }
}

/** Settings' first card: the guides, and making the app your own. */
@Composable
fun HelpAndCustomiseSection(onHelp: () -> Unit, onCustomise: () -> Unit) {
    val p = Rhy.palette
    SettingsCard("Help and customising") {
        Text("Short guides to everything Rhylotic does, each with a way to try it; and swipes, the dock and the toolbar arranged your way.", style = Rhy.type.caption, color = p.inkSoft)
        RhyCardAction("Help", onClick = onHelp, icon = RhyIcons.Info, supporting = "Search the guides", modifier = Modifier.testTag("open-help"))
        RhyCardAction("Customise", onClick = onCustomise, icon = RhyIcons.Settings, supporting = "Swipes, dock order, editor toolbar", modifier = Modifier.testTag("open-customise"))
    }
}
