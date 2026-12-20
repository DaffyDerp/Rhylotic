package com.daffyderp.rhylotic

import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.designsystem.paperGrain
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.MessageState

/** From this width (tablets, phones in landscape, unfolded foldables) the list and the note sit side by side. */
const val TWO_PANE_DP = 600

@Composable
fun twoPane(): Boolean = LocalConfiguration.current.screenWidthDp >= TWO_PANE_DP

/**
 * The notes list beside the open note. The list keeps a comfortable reading width; the note gets
 * the rest. With no note open, the right side says so quietly.
 */
@Composable
fun NotesTwoPane(list: @Composable () -> Unit, detail: (@Composable () -> Unit)?, choosing: Boolean = false) {
    val listWidth = if (LocalConfiguration.current.screenWidthDp >= 900) 400.dp else 340.dp
    // The list stays on the desk; the open note is a sheet of paper lying beside it.
    val p = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    Row(Modifier.fillMaxSize().background(p.canvas).paperGrain(p)) {
        // The list is clipped to its own pane: nothing in it (a scrolled chip row, a card's
        // shadow) may slide under the note beside it.
        Box(Modifier.width(listWidth).fillMaxHeight().clipToBounds()) { list() }
        Box(
            Modifier.weight(1f).fillMaxHeight().padding(start = 4.dp, top = 10.dp, end = 12.dp, bottom = 12.dp)
                .raisedSurface(p, androidx.compose.foundation.shape.RoundedCornerShape(22.dp), color = p.page, lifted = true)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp)),
        ) {
            androidx.compose.runtime.CompositionLocalProvider(com.daffyderp.rhylotic.core.designsystem.LocalRhyPalette provides p.copy(canvas = p.page)) {
                if (detail != null) detail()
                // While notes are being chosen New note has stepped aside, so don't offer it.
                else if (choosing) MessageState(RhyIcons.Book, "Choosing notes", "Tap notes on the left to add them, or press Back when you're done.")
                else MessageState(RhyIcons.Book, "No note open", "Pick a note on the left, or start a new one.", tip = "With a keyboard: Ctrl N starts a note, Ctrl P goes to any note by name.")
            }
        }
    }
}

/**
 * Notes on a wide screen, as the app draws it: the two panes over one window-wide places dock, so
 * the places sit where they do on every other place. While notes are being chosen the dock gives
 * way and the selection's actions take the bottom of the list pane, under the cards they act on and
 * in the same pane as the "2 selected" bar above them (the note beside the list isn't part of the
 * selection); the window never shows two bottom bars. MainActivity and the screenshot tests both
 * draw wide Notes through this.
 *
 * [list] gets the callback to report selection with ([NotesListContent]'s onSelectingChanged).
 */
@Composable
fun NotesWideLayout(
    onPlace: (com.daffyderp.rhylotic.feature.notes.Place) -> Unit,
    primary: com.daffyderp.rhylotic.feature.notes.DockPrimary,
    detail: (@Composable () -> Unit)?,
    initialFanOpen: Boolean = false,
    list: @Composable (onSelectingChanged: (Boolean) -> Unit) -> Unit,
) {
    var selecting by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    com.daffyderp.rhylotic.feature.notes.PlaceLayout(
        com.daffyderp.rhylotic.feature.notes.Place.Notes, onPlace, primary,
        initialFanOpen = initialFanOpen, showDock = !selecting,
    ) {
        NotesTwoPane(list = { list { selecting = it } }, detail = detail, choosing = selecting)
    }
}

/**
 * Editor state for notes opened in the right pane, one store per note. It lives in a ViewModel, so
 * it survives rotation, and a note's store is released once its pane is closed or shows another
 * note (the editor has saved by then: it saves when it leaves the screen).
 */
class PaneStores : androidx.lifecycle.ViewModel() {
    private val stores = HashMap<String, androidx.lifecycle.ViewModelStore>()

    fun owner(id: String): androidx.lifecycle.ViewModelStoreOwner {
        val store = stores.getOrPut(id) { androidx.lifecycle.ViewModelStore() }
        return object : androidx.lifecycle.ViewModelStoreOwner { override val viewModelStore = store }
    }

    /** Clears every store but [keep]'s. */
    fun release(keep: String?) { stores.keys.filter { it != keep }.forEach { stores.remove(it)?.clear() } }

    val size: Int get() = stores.size

    override fun onCleared() { stores.values.forEach { it.clear() }; stores.clear() }
}
