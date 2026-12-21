package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.feature.notes.CardMenuItems
import com.daffyderp.rhylotic.feature.notes.FolderPickerContent
import com.daffyderp.rhylotic.feature.notes.HomeContent
import com.daffyderp.rhylotic.feature.notes.HomeLayout
import com.daffyderp.rhylotic.feature.notes.NO_CURRENT
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import com.daffyderp.rhylotic.feature.notes.PlacesSheetContent
import com.daffyderp.rhylotic.feature.notes.PlacesSummary
import com.daffyderp.rhylotic.feature.notes.noteMoveTargets
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The library's changed screens, on a phone and at 2.0× text on 360 dp: the home folded short
 * with its one writing line and the Notes head; the home with nothing yet; the top of a library
 * whose notes are all in folders; choosing notes (chips and Sort at rest); the folder picker,
 * whole and narrowed; the Places sheet; a card's menu with Pin and Favourite explained.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LibraryScreenshotTest {
    private val phone = "w411dp-h891dp-normal-long-notround-port-hdpi"
    private val small = "w360dp-h640dp-normal-notlong-notround-port-hdpi"
    private val themes get() = if (System.getenv("LIBRARY_THEMES") == "all") listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT) else listOf(ThemeChoice.LIGHT)
    private fun wanted(name: String) = System.getenv("SHOTS")?.split(",")?.any { name.startsWith(it) } ?: true

    private val manyFolders = SampleDepth.folders + listOf("Research", "Letters to send", "Garden", "Drafts", "Travel", "Recipes").mapIndexed { i, n ->
        SampleDepth.folders[0].copy(id = "x$i", name = n, parentId = if (n == "Drafts") SampleDepth.folders[0].id else null, icon = null, color = 0)
    }
    private val unfiled = SampleDepth.summaries.filter { it.folderId == null }
    /** As HomeDashboard gathers it: an unfiled pinned note leads the list, so the home's Pinned leaves it out. */
    private val asTheAppGathersIt = SampleDepth.home.copy(
        pinned = SampleDepth.home.pinned.filter { it.folderId != null },
        pinnedUnfiled = SampleDepth.home.pinned.count { it.folderId == null },
    )

    @Composable private fun menuCard(content: @Composable () -> Unit) = Box(Modifier.padding(24.dp)) {
        Column(Modifier.width(300.dp).raisedSurface(Rhy.palette, RhyShapes.card).padding(vertical = 8.dp)) { content() }
    }

    val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
        "library-home" to {
            NotesListContent(
                SampleDepth.list, SampleData.paged(unfiled), NotesListActions(),
                home = { HomeContent(asTheAppGathersIt, collapsed = HomeLayout.DEFAULT_COLLAPSED) }, homeShown = true,
            )
        },
        "library-home-empty" to { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { HomeContent(SampleDepth.emptyHome, collapsed = HomeLayout.DEFAULT_COLLAPSED) } },
        "library-top-all-filed" to { NotesListContent(SampleDepth.list, SampleData.paged(emptyList()), NotesListActions(), notesInFolders = 12) },
        "library-choosing" to { NotesListContent(SampleDepth.list.copy(folderId = SampleDepth.folders[0].id), SampleData.paged(SampleDepth.summaries.filter { it.folderId == SampleDepth.folders[0].id }.ifEmpty { SampleDepth.summaries.take(3) }), NotesListActions(), initialSelection = SampleDepth.summaries.take(1).map { it.id }) },
        "library-move-picker" to { Surface(color = MaterialTheme.colorScheme.background) { FolderPickerContent("Move 2 notes to", noteMoveTargets(manyFolders), current = NO_CURRENT, onPick = {}, onCreate = {}) } },
        "library-move-picker-narrowed" to { Surface(color = MaterialTheme.colorScheme.background) { FolderPickerContent("Move 2 notes to", noteMoveTargets(manyFolders), current = null, initialQuery = "dra", onPick = {}, onCreate = {}) } },
        "library-places-sheet" to { PlacesSheetContent(PlacesSummary(2, 5, SampleDepth.smart), { _, _ -> }, {}) },
        "library-card-menu" to { menuCard { CardMenuItems(SampleDepth.summaries.first { it.pinned }, onOpen = {}, onPin = {}, onFavorite = {}, onMove = {}, onArchive = {}, onTrash = {}) } },
    )

    @Test fun screens() {
        for (large in listOf(false, true)) {
            RuntimeEnvironment.setQualifiers(if (large) small else phone)
            RuntimeEnvironment.setFontScale(if (large) 2f else 1f)
            try {
                for (t in themes) for ((name, content) in screens.filter { wanted(it.first) }) {
                    captureRoboImage("build/outputs/roborazzi/${if (large) "LargeText" else "Phone"}/${t.name.lowercase()}/$name.png") {
                        CompositionLocalProvider(LocalInspectionMode provides true) {
                            RhyloticTheme(theme = t) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() } }
                        }
                    }
                }
            } finally { RuntimeEnvironment.setFontScale(1f) }
        }
    }
}
