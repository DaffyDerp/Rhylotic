package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createComposeRule
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import com.daffyderp.rhylotic.feature.notes.Place
import com.daffyderp.rhylotic.feature.notes.PlaceLayout
import com.daffyderp.rhylotic.feature.notes.newNoteDockPrimary
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.flow.first
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The notes screen's bars: search and More on top, the places dock with New note set into it,
 * the fan (in its own window, so whole screens are captured), selection, and the first run.
 * Images go to app/build/outputs/roborazzi/notes-bars/<size>/<theme>/<case>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class NotesBarsScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val themes = listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT)

    /** Enough notes that the list must scroll, ending on a recognisable one. */
    private val many = (1..14).map { i ->
        val base = SampleData.summaries[i % SampleData.summaries.size]
        base.copy(id = "many$i", title = if (i == 14) "The last note in the list" else base.title.ifBlank { "" }, pinned = i == 1)
    }
    private val chosen = listOf(SampleData.summaries[1].id, SampleData.summaries[2].id)

    private val top: Pair<String, @Composable () -> Unit> = "top" to { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions()) }
    private val mid: Pair<String, @Composable () -> Unit> = "scrolled-mid" to { ScrolledTo({ 5 }) { s -> NotesListContent(SampleData.list, SampleData.paged(many), NotesListActions(), listState = s) } }
    private val end: Pair<String, @Composable () -> Unit> = "scrolled-end" to { ScrolledTo({ it - 1 }) { s -> NotesListContent(SampleData.list, SampleData.paged(many), NotesListActions(), listState = s) } }
    private val fan: Pair<String, @Composable () -> Unit> = "fan-open" to { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), initialFanOpen = true) }
    private val selecting: Pair<String, @Composable () -> Unit> = "selecting" to { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), initialSelection = chosen) }
    private val empty: Pair<String, @Composable () -> Unit> = "empty-first-run" to { NotesListContent(SampleData.listEmpty, SampleData.paged(emptyList()), NotesListActions()) }
    private val emptied: Pair<String, @Composable () -> Unit> = "empty-trash-holds-3" to { NotesListContent(SampleData.listEmpty, SampleData.paged(emptyList()), NotesListActions(), trashCount = 3) }
    private val folder: Pair<String, @Composable () -> Unit> = "folder" to { NotesListContent(SampleData.scoped.copy(query = ""), SampleData.paged(SampleData.summaries.take(3)), NotesListActions()) }
    private val search: Pair<String, @Composable () -> Unit> = "search" to { NotesListContent(SampleData.searching, SampleData.paged(SampleData.searchResults), NotesListActions(), initialSearchOpen = true) }

    // Tablet Notes as MainActivity draws it: the two panes over the window-wide dock, with the real
    // New note, the list drawn without its own dock, and the dock giving way while choosing.
    private val twoPane: Pair<String, @Composable () -> Unit> = "two-pane" to { WideNotes(detail = true) }
    private val twoPaneFan: Pair<String, @Composable () -> Unit> = "two-pane-fan" to { WideNotes(detail = true, fanOpen = true) }
    private val twoPaneSelecting: Pair<String, @Composable () -> Unit> = "two-pane-selecting" to { WideNotes(detail = false, selection = chosen) }

    private val nudge: Pair<String, @Composable () -> Unit> = "backup-nudge" to { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), banner = { com.daffyderp.rhylotic.feature.backup.BackupNudgeContent("Last backup 3 weeks ago", "Back up now", {}, {}) }) }

    @Config(qualifiers = PHONE)
    @Test fun phone() = shoot("Phone", listOf(top, mid, end, fan, selecting, empty, folder, search, nudge), themes)

    @Config(qualifiers = PHONE)
    @Test fun phoneExtras() = shoot("Phone", listOf(emptied), listOf(ThemeChoice.LIGHT))

    @Config(qualifiers = SMALL_PHONE)
    @Test fun smallPhone() = shoot("SmallPhone", listOf(top, mid, end, fan, search), themes)

    /** Font scale 2.0 on the small phone: labels whole, nothing covering the list, the first run readable. */
    @Config(qualifiers = SMALL_PHONE, fontScale = 2f)
    @Test fun largeText() = shoot("LargeText", listOf(top, empty, selecting, fan, end, search, nudge), themes)

    /** Wide Notes: the window's dock under both panes, its fan opened from the window-centred New note, and choosing notes. */
    @Config(qualifiers = TABLET)
    @Test fun tablet() = shoot("Tablet", listOf(twoPane, twoPaneFan, twoPaneSelecting), themes)

    /** The dock under an empty place, full width across a 1280dp window, as every place draws it on a big screen: its contents a centred group. */
    private val wideDock: Pair<String, @Composable () -> Unit> = "dock-1280" to { EmptyPlace(fanOpen = false) }
    private val wideDockFan: Pair<String, @Composable () -> Unit> = "dock-1280-fan" to { EmptyPlace(fanOpen = true) }

    @Config(qualifiers = WIDE)
    @Test fun wide() = shoot("Tablet", listOf(wideDock, wideDockFan), themes)

    private fun shoot(dir: String, which: List<Pair<String, @Composable () -> Unit>>, themes: List<ThemeChoice>) {
        var theme by mutableStateOf(themes.first())
        var index by mutableIntStateOf(0)
        compose.setContent {
            key(theme, index) {
                // Inspection mode, like the other screenshot tests: the grain is the baked tile, so images are stable.
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    RhyloticTheme(theme = theme) {
                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { which[index].second() }
                    }
                }
            }
        }
        for (t in themes) for (i in which.indices) {
            theme = t; index = i
            compose.waitForIdle()
            captureScreenRoboImage("build/outputs/roborazzi/notes-bars/$dir/${t.name.lowercase()}/${which[i].first}.png")
        }
    }

    private companion object {
        const val PHONE = "w411dp-h891dp-normal-long-notround-port-hdpi"
        const val SMALL_PHONE = "w360dp-h640dp-normal-notlong-notround-port-hdpi"
        const val TABLET = "w1024dp-h768dp-large-notlong-notround-land-mdpi"
        const val WIDE = "w1280dp-h800dp-xlarge-notlong-notround-land-mdpi"
    }
}

/** Gives the list a state and, once its notes have arrived, jumps to [target] (given the item count). */
@Composable
private fun ScrolledTo(target: (Int) -> Int, content: @Composable (LazyListState) -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(state) {
        snapshotFlow { state.layoutInfo.totalItemsCount }.first { it > 4 }
        state.scrollToItem(target(state.layoutInfo.totalItemsCount))
    }
    content(state)
}

/** The dock's New note as the app builds it, doing nothing. */
private val realPrimary = newNoteDockPrimary({}, {}, {}, {}, {})

/** Wide Notes through the app's own layout: list (no dock of its own) beside the note, the window's dock under both. */
@Composable
private fun WideNotes(detail: Boolean, fanOpen: Boolean = false, selection: List<String> = emptyList()) {
    NotesWideLayout(
        onPlace = {}, primary = realPrimary, initialFanOpen = fanOpen,
        detail = if (detail) ({ EditorContent(SampleData.editorFormatted, SampleData.backlinks, emptyList(), EditorActions()) }) else null,
    ) { onSelectingChanged ->
        NotesListContent(
            SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(),
            initialSelection = selection, showDock = false, onSelectingChanged = onSelectingChanged,
        )
    }
}

/** An empty place (Tasks) with the dock under it, through the app's own PlaceLayout. */
@Composable
private fun EmptyPlace(fanOpen: Boolean) {
    PlaceLayout(Place.Tasks, onPlace = {}, primary = realPrimary, initialFanOpen = fanOpen) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize())
    }
}
