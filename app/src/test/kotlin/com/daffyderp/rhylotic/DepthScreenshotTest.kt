package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.feature.notes.DepthSlip
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The screens section 4b's depth adds or changes (icons and colours, status, appearance,
 * snapshots, the home, favourites, archive, smart folders), shot on their own. Paper on a phone by
 * default; DEPTH_THEMES=all adds Ink and Lamplight, DEPTH_LARGE=1 the 2.0× text on a 360 dp phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class DepthScreenshotTest {
    private val phone = "w411dp-h891dp-normal-long-notround-port-hdpi"
    private val small = "w360dp-h640dp-normal-notlong-notround-port-hdpi"
    private val themes get() = if (System.getenv("DEPTH_THEMES") == "all") listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT) else listOf(ThemeChoice.LIGHT)
    private fun wanted(name: String) = System.getenv("SHOTS")?.split(",")?.any { name.startsWith(it) } ?: true

    private val raw = SampleData.editorFormatted.copy(formatted = false)

    val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
        "depth-home" to { NotesListContent(SampleDepth.list, SampleData.paged(SampleDepth.summaries.filter { it.folderId == null }), NotesListActions(), home = { com.daffyderp.rhylotic.feature.notes.HomeContent(SampleDepth.home) }) },
        "depth-home-whole" to { androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())) { com.daffyderp.rhylotic.feature.notes.HomeContent(SampleDepth.home) } },
        "depth-home-empty" to { androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())) { com.daffyderp.rhylotic.feature.notes.HomeContent(SampleDepth.emptyHome, collapsed = setOf(com.daffyderp.rhylotic.feature.notes.HomeSection.RECENT)) } },
        "depth-place-favourites" to { com.daffyderp.rhylotic.feature.notes.PlaceListContent(com.daffyderp.rhylotic.feature.notes.PlaceKind.FAVOURITES, null, SampleData.paged(SampleDepth.summaries.filter { it.favorite }), SampleDepth.folders, com.daffyderp.rhylotic.feature.notes.PlaceActions()) },
        "depth-place-archive-empty" to { com.daffyderp.rhylotic.feature.notes.PlaceListContent(com.daffyderp.rhylotic.feature.notes.PlaceKind.ARCHIVE, null, SampleData.paged(emptyList()), SampleDepth.folders, com.daffyderp.rhylotic.feature.notes.PlaceActions()) },
        "depth-place-smart" to { com.daffyderp.rhylotic.feature.notes.PlaceListContent(com.daffyderp.rhylotic.feature.notes.PlaceKind.SMART, SampleDepth.smart[0], SampleData.paged(SampleDepth.summaries.filter { it.status == "Draft" || it.status == "Revising" }), SampleDepth.folders, com.daffyderp.rhylotic.feature.notes.PlaceActions()) },
        "depth-smart-editor" to { com.daffyderp.rhylotic.feature.notes.SmartFolderEditorContent(SampleDepth.smart[0], listOf("novel", "reading", "people", "research"), com.daffyderp.rhylotic.core.model.NoteStatus.BUILT_IN, count = { 2 }, onBack = {}, onSave = {}) },
        "depth-cards" to { NotesListContent(SampleDepth.list, SampleData.paged(SampleDepth.summaries), NotesListActions()) },
        "depth-status-slip" to { EditorContent(raw.copy(body = SampleDepth.withLooks(raw.body)), SampleData.backlinks, emptyList(), EditorActions(), initialDepthSlip = DepthSlip.STATUS) },
        "depth-snapshot-slip" to { EditorContent(raw, SampleData.backlinks, emptyList(), EditorActions(), initialDepthSlip = DepthSlip.SNAPSHOT) },
        "depth-versions-named" to {
            val named = SampleWriting.versions.mapIndexed { i, v -> if (i == 1) v.copy(name = "Before the big rewrite") else v }
            com.daffyderp.rhylotic.feature.notes.VersionHistoryPanel(named, SampleWriting.chapterNow, {}, {}, onName = {}, onSnapshot = {})
        },
        "depth-version-compare-named" to {
            val named = SampleWriting.versions.mapIndexed { i, v -> if (i == 1) v.copy(name = "Before the big rewrite") else v }
            com.daffyderp.rhylotic.feature.notes.VersionHistoryPanel(named, SampleWriting.chapterNow, {}, {}, initiallyOpen = named[1].id, onName = {}, onSnapshot = {})
        },
        "depth-appearance-slip" to {
            val body = SampleDepth.withAppearance(raw.body)
            com.daffyderp.rhylotic.core.designsystem.NoteAppearanceScope(com.daffyderp.rhylotic.core.model.NoteLooks.appearance(body)) {
                EditorContent(raw.copy(body = body), SampleData.backlinks, emptyList(), EditorActions(), initialDepthSlip = DepthSlip.APPEARANCE)
            }
        },
        "depth-appearance-read" to {
            val body = SampleDepth.withAppearance(raw.body)
            com.daffyderp.rhylotic.core.designsystem.NoteAppearanceScope(com.daffyderp.rhylotic.core.model.NoteLooks.appearance(body)) {
                EditorContent(SampleData.editorFormatted.copy(body = body), SampleData.backlinks, emptyList(), EditorActions())
            }
        },
        "depth-paper-write" to {
            val body = SampleDepth.withPaper(raw.body, "laid", "airy")
            com.daffyderp.rhylotic.core.designsystem.NoteAppearanceScope(com.daffyderp.rhylotic.core.model.NoteLooks.appearance(body)) {
                EditorContent(raw.copy(body = body), SampleData.backlinks, emptyList(), EditorActions())
            }
        },
        "depth-paper-read" to {
            val body = SampleDepth.withPaper(raw.body, "cotton", "tight")
            com.daffyderp.rhylotic.core.designsystem.NoteAppearanceScope(com.daffyderp.rhylotic.core.model.NoteLooks.appearance(body)) {
                EditorContent(SampleData.editorFormatted.copy(body = body), SampleData.backlinks, emptyList(), EditorActions())
            }
        },
        "depth-looks-slip" to { EditorContent(raw.copy(body = SampleDepth.withLooks(raw.body)), SampleData.backlinks, emptyList(), EditorActions(), initialDepthSlip = DepthSlip.LOOKS) },
    )

    @Test fun screens() {
        for (large in listOfNotNull(false, if (System.getenv("DEPTH_LARGE") == "1") true else null)) {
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

/** Sample notes and folders wearing icons, colours, statuses and stars. */
object SampleDepth {
    val folders = listOf(
        SampleData.folders[0].copy(icon = "book", color = com.daffyderp.rhylotic.core.model.NoteTint.OXBLOOD.index),
        SampleData.folders[1].copy(icon = "lightbulb"),
        SampleData.folders[2].copy(color = com.daffyderp.rhylotic.core.model.NoteTint.SKY.index, icon = "quill"),
    )
    val summaries = SampleData.summaries.mapIndexed { i, n ->
        when (i) {
            0 -> n.copy(icon = "book", color = "oxblood", status = "Draft", favorite = true)
            1 -> n.copy(icon = "quill", color = "sky")
            2 -> n.copy(status = "Revising", color = "plum")
            3 -> n.copy(icon = "lightbulb", status = "Idea")
            5 -> n.copy(status = "Done", favorite = true)
            else -> n
        }
    }
    val list = SampleData.list.copy(folders = folders)

    val smart = listOf(
        com.daffyderp.rhylotic.core.data.SmartFolder("s1", "Drafts this week", "#novel status:Draft status:Revising after:7d", icon = "quill", color = "sky"),
        com.daffyderp.rhylotic.core.data.SmartFolder("s2", "Garden", "#garden", icon = "sprout", color = "sage"),
    )
    private val today = java.time.LocalDate.of(2026, 12, 19)
    private fun task(text: String, note: String, due: java.time.LocalDate) = com.daffyderp.rhylotic.core.model.TaskItem(
        "t-$text", note, null, 0, text, false, com.daffyderp.rhylotic.core.model.TaskLine.When(due, null), null, null, null, "", "", null, null, 0, 0, 0,
    )
    val home = com.daffyderp.rhylotic.feature.notes.HomeData(
        today = today,
        daily = com.daffyderp.rhylotic.feature.notes.HomeDaily("d19", "Fog on the estuary until ten; the ferry ran late."),
        tasksDue = listOf(task("Check the March tide tables", "The crossing", today.minusDays(2)), task("Write to Aunt May about the move", "Letters to send", today)),
        wordsToday = 412, streak = 6, thisWeek = 2_318,
        pinned = summaries.filter { it.pinned },
        recent = summaries.filter { !it.pinned }.take(3),
        favourites = 2, archived = 5, smart = smart, folders = folders,
    )
    val emptyHome = com.daffyderp.rhylotic.feature.notes.HomeData(
        today = today, daily = com.daffyderp.rhylotic.feature.notes.HomeDaily(null, ""), tasksDue = emptyList(),
        wordsToday = 0, streak = 0, thisWeek = 0, pinned = emptyList(), recent = emptyList(), favourites = 0, archived = 0, smart = emptyList(),
    )

    /** The sample note set in Sans at 115%, on a narrow page. */
    fun withAppearance(body: String) = "---\nfont: sans\nfont-size: 115\nwidth: narrow\n---\n$body"

    /** The sample note on [paper] with [lines] line spacing. */
    fun withPaper(body: String, paper: String, lines: String) = "---\npaper: $paper\nline-height: $lines\n---\n$body"

    /** The sample note with an icon and colour in its front matter. */
    fun withLooks(body: String) = "---\nicon: book\ncolor: oxblood\nstatus: Draft\n---\n$body"
}
