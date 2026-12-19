package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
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
fun NotesTwoPane(list: @Composable () -> Unit, detail: (@Composable () -> Unit)?) {
    val listWidth = if (LocalConfiguration.current.screenWidthDp >= 900) 400.dp else 340.dp
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(listWidth).fillMaxHeight()) { list() }
        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (detail != null) detail()
            else MessageState(Icons.Outlined.AutoStories, "No note open", "Pick a note on the left, or start a new one.")
        }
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
