package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The notes list's bars: the labelled bottom bar, search alone up top, and the New note button
 * with its fan. Images go to app/build/outputs/roborazzi/notes-bars/<size>/<theme>/<case>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class NotesBarsScreenshotTest {

    private enum class Size(val qualifiers: String) {
        Phone("w411dp-h891dp-normal-long-notround-port-hdpi"),
        SmallPhone("w360dp-h640dp-normal-notlong-notround-port-hdpi"),
        Tablet("w1024dp-h768dp-large-notlong-notround-land-mdpi"),
    }

    private val themes = listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT)

    /** Enough notes that the list must scroll, ending on a recognisable one. */
    private val many = (1..14).map { i ->
        val base = SampleData.summaries[i % SampleData.summaries.size]
        base.copy(id = "many$i", title = if (i == 14) "The last note in the list" else base.title.ifBlank { "" }, pinned = i == 1)
    }

    private val cases: List<Pair<String, @Composable () -> Unit>> = listOf(
        "top" to { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions()) },
        "end" to { ScrolledToEnd { s -> NotesListContent(SampleData.list, SampleData.paged(many), NotesListActions(), listState = s) } },
        "fan-open" to { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), initialFanOpen = true) },
        "folder" to { NotesListContent(SampleData.scoped.copy(query = ""), SampleData.paged(SampleData.summaries.take(3)), NotesListActions()) },
    )

    private val tabletCases: List<Pair<String, @Composable () -> Unit>> = listOf(
        "two-pane" to { NotesTwoPane(list = { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions()) }, detail = { EditorContent(SampleData.editorFormatted, SampleData.backlinks, emptyList(), EditorActions()) }) },
        "two-pane-fan" to { NotesTwoPane(list = { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), initialFanOpen = true) }, detail = null) },
    )

    @Test fun phone() = shoot(Size.Phone, cases)

    @Test fun smallPhoneEnd() = shoot(Size.SmallPhone, cases.filter { it.first == "end" || it.first == "fan-open" }, listOf(ThemeChoice.LIGHT))

    @Test fun tablet() = shoot(Size.Tablet, tabletCases)

    /** Font scale 2.0 on the small phone: labels must stay whole and nothing may cover the list. */
    @Test fun largeText() {
        RuntimeEnvironment.setFontScale(2f)
        try { shoot(Size.SmallPhone, cases, listOf(ThemeChoice.LIGHT), dir = "LargeText") } finally { RuntimeEnvironment.setFontScale(1f) }
    }

    private fun shoot(size: Size, which: List<Pair<String, @Composable () -> Unit>>, themes: List<ThemeChoice> = this.themes, dir: String = size.name) {
        RuntimeEnvironment.setQualifiers(size.qualifiers)
        for (theme in themes) for ((name, content) in which) {
            captureRoboImage("build/outputs/roborazzi/notes-bars/$dir/${theme.name.lowercase()}/$name.png") {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    RhyloticTheme(theme = theme) {
                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
                    }
                }
            }
        }
    }
}

/** Gives the list a state and, once its notes have arrived, scrolls it to the very end. */
@Composable
private fun ScrolledToEnd(content: @Composable (LazyListState) -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(state) {
        snapshotFlow { state.layoutInfo.totalItemsCount }.first { it > 4 }
        state.scrollToItem(state.layoutInfo.totalItemsCount - 1)
    }
    content(state)
}
