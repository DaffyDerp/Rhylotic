package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.Modifier
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.core.model.UserSettings
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.daffyderp.rhylotic.feature.notes.LocalAttachments
import com.daffyderp.rhylotic.feature.notes.LocalNoteLookup
import com.daffyderp.rhylotic.feature.notes.EditorState
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import com.daffyderp.rhylotic.feature.notes.TagSheetContent
import com.daffyderp.rhylotic.feature.settings.SettingsContent
import com.daffyderp.rhylotic.feature.notes.Place
import com.daffyderp.rhylotic.feature.backup.BackupActions
import com.daffyderp.rhylotic.feature.backup.ImportSectionContent
import com.daffyderp.rhylotic.feature.backup.BackupSectionContent
import com.daffyderp.rhylotic.feature.backup.BackupSettings
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every main screen and state in each theme at two phone sizes.
 * Images go to app/build/outputs/roborazzi/<size>/<theme>/<screen>.png;
 * CI uploads them as the "screenshots" artifact.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenshotTest {

    private enum class Size(val qualifiers: String) {
        Phone("w411dp-h891dp-normal-long-notround-port-hdpi"),
        SmallPhone("w360dp-h640dp-normal-notlong-notround-port-hdpi"),
        Tablet("w1024dp-h768dp-large-notlong-notround-land-mdpi"),
        /** A phone's width on a canvas tall enough for a whole page (Settings top to colophon). */
        WholePage("w411dp-h3000dp-normal-long-notround-port-hdpi"),
        /** At double text size the same page is about twice as long. */
        WholePageTall("w411dp-h6400dp-normal-long-notround-port-hdpi"),
    }

    private val themes = listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT)

    val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
        "notes-list" to { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions()) },
        "notes-backup-nudge" to { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), banner = { com.daffyderp.rhylotic.feature.backup.BackupNudgeContent("Last backup 3 weeks ago", "Back up now", {}, {}) }) },
        "notes-crash-notice" to { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), banner = { com.daffyderp.rhylotic.crash.CrashNoticeContent(visible = true, onShare = {}, onDismiss = {}) }) },
        "notes-selecting" to { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), initialSelection = listOf(SampleData.summaries[1].id, SampleData.summaries[2].id)) },
        "notes-tag-filter" to { NotesListContent(SampleData.tagFiltered, SampleData.paged(SampleData.summaries.filter { "novel" in it.tags }), NotesListActions()) },
        "tag-sheet" to { TagSheetContent(SampleData.tags, selected = "novel", onPick = {}, onRename = {}) },
        "search-results" to { NotesListContent(SampleData.searching, SampleData.paged(SampleData.searchResults), NotesListActions(), initialSearchOpen = true) },
        "search-recent" to { NotesListContent(SampleData.recent, SampleData.paged(SampleData.summaries), NotesListActions(), initialSearchOpen = true) },
        "search-saved" to { NotesListContent(SampleData.searchSaved, SampleData.paged(SampleData.summaries), NotesListActions(), initialSearchOpen = true) },
        "search-tips" to { NotesListContent(SampleData.searchSaved.copy(savedSearches = emptyList()), SampleData.paged(SampleData.summaries), NotesListActions(), initialSearchOpen = true, initialTipsOpen = true) },
        "search-operators" to { NotesListContent(SampleData.searchOperators, SampleData.paged(SampleData.searchResults.take(1)), NotesListActions(), initialSearchOpen = true) },
        "search-scoped" to { NotesListContent(SampleData.scoped, SampleData.paged(SampleData.searchResults.take(1)), NotesListActions(), initialSearchOpen = true) },
        "web" to { asPlace(Place.Web) { com.daffyderp.rhylotic.feature.web.WebContent(SampleData.webLoaded(), focusId = null, onBack = null) } },
        "web-around-note" to { com.daffyderp.rhylotic.feature.web.WebContent(SampleData.webLoaded(), focusId = "w1") },
        "web-filtered" to { asPlace(Place.Web) { com.daffyderp.rhylotic.feature.web.WebContent(SampleData.webLoaded(), focusId = null, onBack = null, initialFilter = SampleData.webFilter) } },
        "web-filter-sheet" to {
            sheetOver({ asPlace(Place.Web) { com.daffyderp.rhylotic.feature.web.WebContent(SampleData.webLoaded(), focusId = null, onBack = null, initialFilter = SampleData.webFilter) } }) {
                com.daffyderp.rhylotic.feature.web.WebFilterSheetContent(SampleData.web.folderTree(), SampleData.web.tagCounts(), SampleData.webFilter, onFilter = {}, showing = SampleData.web.filtered(SampleData.webFilter).nodes.size, onDone = {})
            }
        },
        "web-empty" to { asPlace(Place.Web) { com.daffyderp.rhylotic.feature.web.WebContent(com.daffyderp.rhylotic.feature.web.WebLoad.Loaded(com.daffyderp.rhylotic.core.data.WebGraph(emptyList(), emptyList()), com.daffyderp.rhylotic.feature.web.ForceLayout(0, emptyList())), focusId = null, onBack = null) } },
        // Section 5B: the lonely-notes ring, a lonely note selected (the Web opened from it), a long-press preview.
        "web-lonely-ring" to { asPlace(Place.Web) { com.daffyderp.rhylotic.feature.web.WebContent(SampleData.webLoadedLonely(), focusId = null, onBack = null, initialRing = true) } },
        "web-lonely-selected" to { com.daffyderp.rhylotic.feature.web.WebContent(SampleData.webLoadedLonely(), focusId = "lone1") },
        "web-preview" to { asPlace(Place.Web) { com.daffyderp.rhylotic.feature.web.WebContent(SampleData.webLoadedLonely(), focusId = null, onBack = null, notePreview = { SampleData.webPreviews[it] }, initialPreview = "w3") } },
        "web-loading" to { asPlace(Place.Web) { com.daffyderp.rhylotic.feature.web.WebContent(com.daffyderp.rhylotic.feature.web.WebLoad.Loading, focusId = null, onBack = null) } },
        "notes-loading" to { NotesListContent(SampleData.listLoading, SampleData.paged(emptyList()), NotesListActions()) },
        "notes-empty-first-run" to { NotesListContent(SampleData.listEmpty, SampleData.paged(emptyList()), NotesListActions()) },
        "search-no-results" to { NotesListContent(SampleData.searchNoResults, SampleData.paged(emptyList()), NotesListActions(), initialSearchOpen = true) },
        "editor-find" to { EditorContent(SampleData.editorFormatted.copy(formatted = false), SampleData.backlinks, emptyList(), EditorActions(), initialFind = "the") },
        "editor-paste-link" to { androidx.compose.foundation.layout.Column { com.daffyderp.rhylotic.feature.notes.PasteLinkBar("example.com/tides/harbour-1962", {}, {}) } },
        "editor-goal-slip" to { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = "---\ngoal: 3000\n---\n" + SampleData.editorFormatted.body), SampleData.backlinks, emptyList(), EditorActions(), initialGoalOpen = true) },
        // The header's chips (mark, status, star, goal, session, reminder, the day's words) over front matter folded to one line.
        "editor-header-chips" to {
            val fm = "---\nstatus: Draft\nicon: book\ncolor: sage\ngoal: 3000\nremind: ${java.time.LocalDate.now().plusDays(1)} 09:00\n---\n"
            val st = SampleData.editorRaw.copy(body = fm + SampleData.editorFormatted.body, note = SampleData.editorRaw.note!!.copy(favorite = true))
            EditorContent(st, emptyList(), emptyList(), EditorActions(), writingStats = SampleWriting.stats(), initialSession = SampleWritingTools.session(st.note!!.id))
        },
        "editor-goal" to { EditorContent(SampleData.editorFormatted.copy(body = "---\ngoal: 100\n---\n" + SampleData.editorFormatted.body), SampleData.backlinks, emptyList(), EditorActions()) },
        "daily-folder" to { NotesListContent(SampleData.dailyFolderList, SampleData.paged(SampleData.dailySummaries), NotesListActions(), dailyNotes = SampleData.dailyDays, today = SampleData.dailyToday) },
        "editor-daily" to { EditorContent(SampleData.editorDaily, emptyList(), emptyList(), EditorActions(), daily = com.daffyderp.rhylotic.feature.notes.DailyInfo(SampleData.dailyToday, SampleData.dailyDays.keys) {}) },
        "manuscript-binder" to { com.daffyderp.rhylotic.feature.notes.ManuscriptContent(com.daffyderp.rhylotic.feature.notes.ManuscriptUi.Ready(SampleManuscript.state)) },
        "manuscript-rearranging" to { com.daffyderp.rhylotic.feature.notes.ManuscriptContent(com.daffyderp.rhylotic.feature.notes.ManuscriptUi.Ready(SampleManuscript.state), initialRearranging = true) },
        "manuscript-compile" to { com.daffyderp.rhylotic.feature.notes.ManuscriptContent(com.daffyderp.rhylotic.feature.notes.ManuscriptUi.Ready(SampleManuscript.state), initialCompileOpen = true) },
        "manuscript-details" to { com.daffyderp.rhylotic.feature.notes.ManuscriptContent(com.daffyderp.rhylotic.feature.notes.ManuscriptUi.Ready(SampleManuscript.state), initialDetailsOpen = true) },
        "manuscript-compile-locked" to { com.daffyderp.rhylotic.feature.notes.ManuscriptContent(com.daffyderp.rhylotic.feature.notes.ManuscriptUi.Ready(SampleManuscript.locked), initialCompileOpen = true, initialLockedWarning = true) },
        "manuscript-empty" to { com.daffyderp.rhylotic.feature.notes.ManuscriptContent(com.daffyderp.rhylotic.feature.notes.ManuscriptUi.Ready(SampleManuscript.state.let { it.copy(planned = it.planned.copy(chapters = emptyList())) })) },
        "manuscript-corkboard" to { com.daffyderp.rhylotic.feature.notes.ManuscriptContent(com.daffyderp.rhylotic.feature.notes.ManuscriptUi.Ready(SampleManuscript.state), initialMode = com.daffyderp.rhylotic.feature.notes.ManuscriptMode.Corkboard) },
        // Mid-drag: "The quay" lifted out of chapter two and carried into chapter one, the cards stepping aside for its gap.
        "manuscript-corkboard-dragging" to { com.daffyderp.rhylotic.feature.notes.ManuscriptContent(com.daffyderp.rhylotic.feature.notes.ManuscriptUi.Ready(SampleManuscript.state), initialMode = com.daffyderp.rhylotic.feature.notes.ManuscriptMode.Corkboard, initialLift = com.daffyderp.rhylotic.feature.notes.ManuscriptLift.Scene("s3", "c2") to com.daffyderp.rhylotic.feature.notes.ManuscriptDrop("c1", 1)) },
        "manuscript-binder-dragging" to { com.daffyderp.rhylotic.feature.notes.ManuscriptContent(com.daffyderp.rhylotic.feature.notes.ManuscriptUi.Ready(SampleManuscript.state), initialLift = com.daffyderp.rhylotic.feature.notes.ManuscriptLift.Scene("s3", "c2") to com.daffyderp.rhylotic.feature.notes.ManuscriptDrop("c1", 1)) },
        "tablet-manuscript-corkboard" to { com.daffyderp.rhylotic.feature.notes.ManuscriptContent(com.daffyderp.rhylotic.feature.notes.ManuscriptUi.Ready(SampleManuscript.state), initialMode = com.daffyderp.rhylotic.feature.notes.ManuscriptMode.Corkboard) },
        "editor-formatted" to { EditorContent(SampleData.editorFormatted, SampleData.backlinks, emptyList(), EditorActions()) },
        // Section 2: the writing tools.
        "editor-find-replace" to { EditorContent(SampleData.editorFormatted.copy(formatted = false), SampleData.backlinks, emptyList(), EditorActions(), initialFind = "ferry", initialReplaceOpen = true) },
        "editor-outline" to { androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { com.daffyderp.rhylotic.feature.notes.OutlinePanel(SampleWriting.manuscript, SampleWriting.manuscript.indexOf("The ferry"), {}, { _, _ -> }, {}, {}) } },
        "editor-versions" to { androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { com.daffyderp.rhylotic.feature.notes.VersionHistoryPanel(SampleWriting.versions, SampleWriting.chapterNow, {}, {}) } },
        "editor-version-compare" to { androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { com.daffyderp.rhylotic.feature.notes.VersionHistoryPanel(SampleWriting.versions, SampleWriting.chapterNow, {}, {}, initiallyOpen = 2) } },
        "editor-comments" to { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = SampleWriting.chapterNow), emptyList(), emptyList(), EditorActions(), comments = SampleWriting.comments, initialCursor = 0) },
        "editor-comments-sheet" to { androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { com.daffyderp.rhylotic.feature.notes.CommentsPanel(SampleWriting.comments, SampleWriting.chapterNow, { _, _ -> }, {}, { _, _ -> }, {}) } },
        "editor-comment-slip" to { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = SampleWriting.chapterNow), emptyList(), emptyList(), EditorActions(), initialCursor = 0, initialCommentDraft = "the light went flat" to SampleWriting.chapterNow.indexOf("the light went flat")) },
        "editor-table" to { androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { com.daffyderp.rhylotic.feature.notes.TableEditor(com.daffyderp.rhylotic.core.model.MarkdownTable.at(SampleWriting.table, 1)!!.table, isNew = false, onDone = {}, onCancel = {}) } },
        "editor-image-size" to { androidx.compose.runtime.CompositionLocalProvider(com.daffyderp.rhylotic.feature.notes.LocalAttachments provides SampleAttachments) { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = SampleWriting.withImage), emptyList(), emptyList(), EditorActions(), initialCursor = SampleWriting.withImage.indexOf("![") + 3) } },
        "editor-image-reading" to { androidx.compose.runtime.CompositionLocalProvider(com.daffyderp.rhylotic.feature.notes.LocalAttachments provides SampleAttachments) { EditorContent(SampleData.editorFormatted.copy(formatted = true, body = SampleWriting.withImage), emptyList(), emptyList(), EditorActions()) } },
        "editor-format-bar" to { EditorContent(SampleData.editorRaw.copy(title = "Harbour notes", body = SampleWriting.formatted), emptyList(), emptyList(), EditorActions(), initialCursor = SampleWriting.formatted.indexOf("Lamps"), initialHighlightOpen = true) },
        "editor-format-read" to { EditorContent(SampleData.editorFormatted.copy(title = "Harbour notes", body = SampleWriting.formatted), emptyList(), emptyList(), EditorActions()) },
        "editor-insert-menu" to { EditorContent(SampleData.editorRaw.copy(title = "Harbour notes", body = SampleWriting.formatted), emptyList(), emptyList(), EditorActions(onPick = { _, _ -> }, storeAttachment = { _, _, _, _ -> }), initialCursor = SampleWriting.formatted.length, initialInsertOpen = true) },
        "editor-insert-read" to { EditorContent(SampleData.editorFormatted.copy(title = "Harbour notes", body = SampleWriting.inserted), emptyList(), emptyList(), EditorActions()) },
        "editor-sketch" to { EditorContent(SampleData.editorRaw.copy(title = "Harbour notes", body = SampleWriting.formatted), emptyList(), emptyList(), EditorActions(storeAttachment = { _, _, _, _ -> }), initialSketch = SampleWriting.sketch) },
        "editor-format-slip" to { EditorContent(SampleData.editorRaw.copy(title = "Harbour notes", body = SampleWriting.formatted), emptyList(), emptyList(), EditorActions(), initialCursor = SampleWriting.formatted.indexOf("Lamps"), initialFormatSlip = true) },
        "editor-note-info" to { androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            com.daffyderp.rhylotic.feature.notes.NoteInfoPanel(
                title = "Harbour notes", createdAt = 1_765_000_000_000L, updatedAt = 1_766_200_000_000L,
                facts = com.daffyderp.rhylotic.feature.notes.NoteFacts.of(SampleWriting.formatted + "\n\nSee [[Tide tables]] and [[Boats]].\n\n![](att:p1)\n[📎 Mooring plan.pdf](att:f1)", listOf("harbour")),
                whereabouts = com.daffyderp.rhylotic.feature.notes.NoteWhereabouts(listOf("Work", "Boats"), listOf(
                    com.daffyderp.rhylotic.feature.notes.AttachmentRow("p1", "Quay at low tide.jpg", "image/jpeg", 1_840_000),
                    com.daffyderp.rhylotic.feature.notes.AttachmentRow("f1", "Mooring plan.pdf", "application/pdf", 212_000))),
                backlinks = listOf("r" to "Rota", "w" to "Winter jobs"), versions = 7,
                onOpenLink = {}, onOpenNote = {}, onOpenAttachment = {}, onVersions = {},
            )
        } },
        "editor-footnotes" to { EditorContent(SampleData.editorFormatted.copy(formatted = true, body = SampleWriting.footnoted), emptyList(), emptyList(), EditorActions()) },
        // Section 2 evidence: the switcher, the shortcuts card, focus, full screen, the session line,
        // mentions and block references in Read, the outline mid-drag, a table and a daily note in Read.
        "switcher" to { androidx.compose.foundation.layout.Box { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions()); com.daffyderp.rhylotic.feature.notes.QuickSwitcher(SampleWriting.switcherNotes, SampleWriting.commands, {}, {}, {}) } },
        "switcher-commands" to { androidx.compose.foundation.layout.Box { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions()); com.daffyderp.rhylotic.feature.notes.QuickSwitcher(SampleWriting.switcherNotes, SampleWriting.commands, {}, {}, {}, initialQuery = ">") } },
        "editor-shortcuts" to { sheetOver({ EditorContent(SampleData.editorRaw, emptyList(), emptyList(), EditorActions()) }) { com.daffyderp.rhylotic.feature.notes.ShortcutsSheet() } },
        "editor-focus" to { EditorContent(SampleData.editorRaw.copy(body = SampleWriting.chapterNow), emptyList(), emptyList(), EditorActions(), initialCursor = SampleWriting.chapterNow.indexOf("counted"), initialFocusMode = true) },
        // Typewriter scrolling while drafting at the very end of a long chapter: the line sits 42% down, with room below.
        "editor-typewriter-end" to { EditorContent(SampleData.editorRaw.copy(body = SampleWriting.draftToTheEnd), emptyList(), emptyList(), EditorActions(), initialCursor = SampleWriting.draftToTheEnd.length, initialTypewriter = true) },
        "editor-full-screen" to { EditorContent(SampleData.editorRaw.copy(body = SampleWriting.chapterNow), emptyList(), emptyList(), EditorActions(), initialCursor = SampleWriting.chapterNow.length, initialFullScreen = true) },
        // A manuscript scene with its research up (a sheet over the writing on a phone).
        "editor-research-pane" to { EditorContent(SampleData.editorRaw.copy(title = "The storm", body = SampleWriting.chapterNow), emptyList(), emptyList(), EditorActions(), research = SampleManuscript.research, initialResearch = "r2", initialCursor = SampleWriting.chapterNow.indexOf("counted")) },
        "editor-session-stats" to { EditorContent(SampleData.editorRaw.copy(body = SampleWriting.chapterNow), emptyList(), emptyList(), EditorActions(), writingStats = SampleWriting.stats()) },
        "editor-mentions" to { EditorContent(SampleData.editorFormatted.copy(body = SampleWriting.ferryLine), emptyList(), emptyList(), EditorActions(), mentions = SampleWriting.mentions) },
        "editor-block-ref" to { CompositionLocalProvider(LocalNoteLookup provides SampleWriting.lookup) { EditorContent(SampleData.editorFormatted.copy(body = SampleWriting.withBlockRef), emptyList(), emptyList(), EditorActions()) } },
        "editor-outline-drag" to { androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { com.daffyderp.rhylotic.feature.notes.OutlinePanel(SampleWriting.manuscript, SampleWriting.manuscript.indexOf("The ferry"), {}, { _, _ -> }, {}, {}, initialDrag = 5 to -2) } },
        "editor-table-grid" to { EditorContent(SampleData.editorRaw.copy(title = "Chapters", body = "Where the draft stands.\n\n" + SampleWriting.table + "\n\nThe storm needs a second pass."), emptyList(), emptyList(), EditorActions(), initialCursor = 0) },
        "editor-daily-read" to { EditorContent(SampleData.editorDaily.copy(formatted = true), emptyList(), emptyList(), EditorActions(), daily = com.daffyderp.rhylotic.feature.notes.DailyInfo(SampleData.dailyToday, SampleData.dailyDays.keys) {}) },
        "editor-image" to {
            CompositionLocalProvider(LocalAttachments provides SampleAttachments) {
                EditorContent(
                    SampleData.editorFormatted.copy(body = "Drew this at the quay in October.\n\n![Harbour sketch](att:harbour)\n\nThe view from the ferry's rail, for chapter 3."),
                    emptyList(), emptyList(), EditorActions(),
                )
            }
        },
        "editor-link-autocomplete" to {
            val body = "Mara takes the night ferry. See [[Ch"
            EditorContent(
                SampleData.editorRaw.copy(body = body),
                emptyList(), emptyList(),
                EditorActions(suggestTitles = { listOf("Character notes", "Chapter outline", "Chapter 3 draft") }),
                initialCursor = body.length,
            )
        },
        "editor-embed" to {
            CompositionLocalProvider(
                LocalNoteLookup provides com.daffyderp.rhylotic.feature.notes.NoteLookup { t ->
                    if (t == "Character notes") com.daffyderp.rhylotic.feature.notes.EmbeddedNoteText("Character notes", "- Mara Quinn\n- Tom Calloway\n- Edie") else null
                },
            ) {
                EditorContent(
                    SampleData.editorFormatted.copy(body = "Who is on the ferry:\n\n![[Character notes]]\n\nAnd the plan:\n\n![[Chapter outline]]"),
                    emptyList(), emptyList(), EditorActions(),
                )
            }
        },
        "editor-cover" to {
            CompositionLocalProvider(LocalAttachments provides SampleAttachments) {
                EditorContent(
                    SampleData.editorFormatted.copy(body = "---\ncover: att:harbour\n---\nDrawn at the quay in October, the morning the ferry was late.\n\n## Where\nThe harbour wall, looking east."),
                    emptyList(), emptyList(), EditorActions(),
                )
            }
        },
        "template-picker" to {
            com.daffyderp.rhylotic.feature.notes.TemplatePickerContent(SampleData.yourTemplates, com.daffyderp.rhylotic.core.model.BuiltInTemplates.all, {}, {}, {}, {})
        },
        "template-picker-first-time" to {
            com.daffyderp.rhylotic.feature.notes.TemplatePickerContent(emptyList(), com.daffyderp.rhylotic.core.model.BuiltInTemplates.all, {}, {}, {}, {})
        },
        "template-picker-no-match" to {
            com.daffyderp.rhylotic.feature.notes.TemplatePickerContent(SampleData.yourTemplates, com.daffyderp.rhylotic.core.model.BuiltInTemplates.all, {}, {}, {}, {}, initialQuery = "spaceship")
        },
        "template-questions" to {
            // The dialog's card over a dimmed page, as the dialog window shows it.
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().androidxBackground(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 40.dp)) {
                    com.daffyderp.rhylotic.feature.notes.TemplateQuestionsCard(
                        "Trip plan", listOf("Where to?", "Who's coming?", "When?"),
                        androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateMapOf("Where to?" to "Lisbon") }, {}, {},
                    )
                }
            }
        },
        "editor-template" to { EditorContent(SampleData.editorTemplate, emptyList(), emptyList(), EditorActions(), initialCursor = 0) },
        "editor-from-template" to { EditorContent(SampleData.editorFromTemplate, emptyList(), emptyList(), EditorActions()) },
        "collection-gallery" to { androidx.compose.runtime.CompositionLocalProvider(com.daffyderp.rhylotic.feature.notes.LocalAttachments provides SampleAttachments) { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.collection(com.daffyderp.rhylotic.core.model.ViewType.GALLERY), today = java.time.LocalDate.of(2026, 12, 18)) } },
        "collection-board" to { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.collection(com.daffyderp.rhylotic.core.model.ViewType.BOARD), today = java.time.LocalDate.of(2026, 12, 18)) },
        "collection-table" to { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.collection(com.daffyderp.rhylotic.core.model.ViewType.TABLE), today = java.time.LocalDate.of(2026, 12, 18)) },
        "collection-list" to { androidx.compose.runtime.CompositionLocalProvider(com.daffyderp.rhylotic.feature.notes.LocalAttachments provides SampleAttachments) { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.collection(com.daffyderp.rhylotic.core.model.ViewType.LIST), today = java.time.LocalDate.of(2026, 12, 18)) } },
        "collection-calendar" to { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.collection(com.daffyderp.rhylotic.core.model.ViewType.CALENDAR), today = java.time.LocalDate.of(2026, 12, 18)) },
        "collection-empty" to { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.collection(com.daffyderp.rhylotic.core.model.ViewType.GALLERY, empty = true)) },
        "collection-loading" to { com.daffyderp.rhylotic.feature.notes.CollectionContent(com.daffyderp.rhylotic.feature.notes.CollectionUi.Loading) },
        "collection-filtered" to { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.filteredCollection(), today = java.time.LocalDate.of(2026, 12, 18)) },
        "collection-no-match" to { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.filteredCollection(noMatch = true), today = java.time.LocalDate.of(2026, 12, 18)) },
        "collection-filters" to { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.filteredCollection(), today = java.time.LocalDate.of(2026, 12, 18), initialPage = com.daffyderp.rhylotic.feature.notes.CollectionPage.Filters) },
        "collection-filter-edit" to { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.filteredCollection(), today = java.time.LocalDate.of(2026, 12, 18), initialPage = com.daffyderp.rhylotic.feature.notes.CollectionPage.Filter(1)) },
        "collection-fields" to { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.collection(com.daffyderp.rhylotic.core.model.ViewType.TABLE), today = java.time.LocalDate.of(2026, 12, 18), initialPage = com.daffyderp.rhylotic.feature.notes.CollectionPage.Fields) },
        "collection-field-choice" to { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.collection(com.daffyderp.rhylotic.core.model.ViewType.TABLE), today = java.time.LocalDate.of(2026, 12, 18), initialPage = com.daffyderp.rhylotic.feature.notes.CollectionPage.Field("f3")) },
        "collection-field-new" to { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.collection(com.daffyderp.rhylotic.core.model.ViewType.TABLE), today = java.time.LocalDate.of(2026, 12, 18), initialPage = com.daffyderp.rhylotic.feature.notes.CollectionPage.NewField) },
        "collection-views" to { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.collection(com.daffyderp.rhylotic.core.model.ViewType.TABLE), today = java.time.LocalDate.of(2026, 12, 18), initialPage = com.daffyderp.rhylotic.feature.notes.CollectionPage.Views) },
        "collection-view-new" to { com.daffyderp.rhylotic.feature.notes.CollectionContent(SampleData.collection(com.daffyderp.rhylotic.core.model.ViewType.TABLE), today = java.time.LocalDate.of(2026, 12, 18), initialPage = com.daffyderp.rhylotic.feature.notes.CollectionPage.NewView) },
        "collection-starters" to { com.daffyderp.rhylotic.feature.notes.CollectionStarterContent("Books") {} },
        "editor-item" to { EditorContent(SampleData.editorItem, emptyList(), emptyList(), EditorActions(), collection = SampleData.books) },
        "tasks" to { asPlace(Place.Tasks) { com.daffyderp.rhylotic.feature.notes.TasksContent(com.daffyderp.rhylotic.feature.notes.TasksUi.Ready(SampleData.tasks), today = java.time.LocalDate.of(2026, 12, 18), now = java.time.LocalTime.of(9, 0), actions = com.daffyderp.rhylotic.feature.notes.TasksActions(onBack = null)) } },
        "tasks-calendar" to { asPlace(Place.Tasks) { com.daffyderp.rhylotic.feature.notes.TasksContent(com.daffyderp.rhylotic.feature.notes.TasksUi.Ready(SampleData.tasks), today = java.time.LocalDate.of(2026, 12, 18), initialCalendar = true, now = java.time.LocalTime.of(9, 0), actions = com.daffyderp.rhylotic.feature.notes.TasksActions(onBack = null)) } },
        "tasks-empty" to { asPlace(Place.Tasks) { com.daffyderp.rhylotic.feature.notes.TasksContent(com.daffyderp.rhylotic.feature.notes.TasksUi.Ready(emptyList()), today = java.time.LocalDate.of(2026, 12, 18), actions = com.daffyderp.rhylotic.feature.notes.TasksActions(onBack = null)) } },
        "tasks-loading" to { asPlace(Place.Tasks) { com.daffyderp.rhylotic.feature.notes.TasksContent(com.daffyderp.rhylotic.feature.notes.TasksUi.Loading, actions = com.daffyderp.rhylotic.feature.notes.TasksActions(onBack = null)) } },
        "task-sheet" to { androidx.compose.foundation.layout.Column { com.daffyderp.rhylotic.feature.notes.TaskSheetContent(SampleData.tasks.first { it.id == "backup" }, java.time.LocalDate.of(2026, 12, 18), com.daffyderp.rhylotic.feature.notes.TasksActions(), onDone = {}) } },
        "capture" to { com.daffyderp.rhylotic.feature.notes.CaptureContent("Ferry timetable, winter 1962\nDep. 06:10 and 14:30, no Sunday sailings", false, listOf(com.daffyderp.rhylotic.feature.notes.CaptureItemUi("Photo 1.jpg", "image/jpeg"), com.daffyderp.rhylotic.feature.notes.CaptureItemUi("Voice note.m4a", "audio/mp4", 42_000)), null, null, com.daffyderp.rhylotic.feature.notes.CaptureActions()) },
        "capture-recording" to { com.daffyderp.rhylotic.feature.notes.CaptureContent("", false, emptyList(), 17_000, null, com.daffyderp.rhylotic.feature.notes.CaptureActions()) },
        "capture-task" to { com.daffyderp.rhylotic.feature.notes.CaptureContent("Call the harbour museum about the archive", true, emptyList(), null, null, com.daffyderp.rhylotic.feature.notes.CaptureActions()) },
        "activity" to {
            val base = java.time.LocalDate.of(2026, 12, 18).atTime(9, 0).atZone(java.time.ZoneId.of("America/Chicago")).toInstant().toEpochMilli()
            val h = 3_600_000L
            com.daffyderp.rhylotic.feature.notes.ActivityContent(
                listOf(
                    com.daffyderp.rhylotic.core.data.ActivityEntry(7, base + 5 * h, com.daffyderp.rhylotic.core.data.ActivityKind.BACKED_UP, null, "Rhylotic backup 2026-12-18.sealed", null),
                    com.daffyderp.rhylotic.core.data.ActivityEntry(6, base + 4 * h, com.daffyderp.rhylotic.core.data.ActivityKind.EDITED, "n1", "The crossing", null),
                    com.daffyderp.rhylotic.core.data.ActivityEntry(5, base + 2 * h, com.daffyderp.rhylotic.core.data.ActivityKind.TRASHED, "n2", "Old idea", null),
                    com.daffyderp.rhylotic.core.data.ActivityEntry(4, base + h, com.daffyderp.rhylotic.core.data.ActivityKind.CREATED, "n3", "Ferry timetable", null),
                    com.daffyderp.rhylotic.core.data.ActivityEntry(3, base - 20 * h, com.daffyderp.rhylotic.core.data.ActivityKind.IMPORTED, null, "410 new, 0 updated", "57 attachments"),
                    com.daffyderp.rhylotic.core.data.ActivityEntry(2, base - 22 * h, com.daffyderp.rhylotic.core.data.ActivityKind.EMPTIED, null, "3 notes", null),
                ),
                zone = java.time.ZoneId.of("America/Chicago"), today = java.time.LocalDate.of(2026, 12, 18),
            )
        },
        "activity-empty" to { com.daffyderp.rhylotic.feature.notes.ActivityContent(emptyList()) },
        "editor-locked" to { EditorContent(EditorState(loading = false, note = SampleData.notes[0].copy(title = "Codes", body = "", lockPayload = "rv1:x"), title = "Codes", lockedClosed = true, formatted = true), emptyList(), emptyList(), EditorActions()) },
        "editor-locked-wrong" to { EditorContent(EditorState(loading = false, note = SampleData.notes[0].copy(title = "Locked note", body = "", lockPayload = "rv1:x"), title = "Locked note", lockedClosed = true, formatted = true, lockError = "That isn't the lock password."), emptyList(), emptyList(), EditorActions(vault = { Triple(true, false, true) })) },
        "notes-swipe" to {
            // Both swipes half-way, drawn still: pin on the left, trash on the right.
            androidx.compose.foundation.layout.Column {
                for ((dir, dx) in listOf(androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd to 140, androidx.compose.material3.SwipeToDismissBoxValue.EndToStart to -140)) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(96.dp)) {
                        com.daffyderp.rhylotic.feature.notes.SwipeBackground(dir, armed = true, pinned = false)
                        // The note card itself, slid aside as the real row slides.
                        androidx.compose.foundation.layout.Box(Modifier.offset(dx.dp, 0.dp).fillMaxSize().padding(horizontal = 20.dp, vertical = 5.dp)) {
                            com.daffyderp.rhylotic.core.designsystem.RhyCard(Modifier.fillMaxSize()) {
                                androidx.compose.material3.Text(SampleData.summaries[1].displayTitle, style = MaterialTheme.typography.titleMedium)
                                androidx.compose.material3.Text(SampleData.summaries[1].preview, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        "tablet-two-pane" to { asPlace(Place.Notes) { NotesTwoPane(list = { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), showDock = false) }, detail = { EditorContent(SampleData.editorFormatted, SampleData.backlinks, emptyList(), EditorActions()) }) } },
        "tablet-no-note" to { asPlace(Place.Notes) { NotesTwoPane(list = { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), showDock = false) }, detail = null) } },
        "trash" to { com.daffyderp.rhylotic.feature.notes.TrashContent(SampleData.trashed, SampleData.folders) },
        "trash-empty" to { com.daffyderp.rhylotic.feature.notes.TrashContent(emptyList(), emptyList()) },
        "app-lock" to { com.daffyderp.rhylotic.feature.notes.AppLockGate(error = null, fingerprint = true, onUnlock = {}, onFingerprint = {}, onForgot = {}) },
        "app-lock-wrong" to { com.daffyderp.rhylotic.feature.notes.AppLockGate(error = "That isn't the lock password.", fingerprint = false, onUnlock = {}, onFingerprint = {}, onForgot = {}) },
        "editor-raw" to { EditorContent(SampleData.editorRaw, emptyList(), emptyList(), EditorActions()) },
        // The cursor in the bold words of a paragraph that also holds links: only the bold's ** show.
        "editor-cursor-in-paragraph" to { EditorContent(SampleData.editorRaw, emptyList(), emptyList(), EditorActions(), initialCursor = SampleData.body.indexOf("night ferry") + 3); StyledAsFocused() },
        "editor-loading" to { EditorContent(EditorState(loading = true), emptyList(), emptyList(), EditorActions()) },
        "editor-error-missing" to { EditorContent(SampleData.editorMissing, emptyList(), emptyList(), EditorActions()) },
        "settings" to { asPlace(Place.Settings) { SettingsContent(UserSettings(theme = shooting), versionName = BuildConfig.VERSION_NAME, onBack = null, extraSections = { allSections() }) } },
        // Storage with locked notes closed: it says so and offers the lock password (FEATURES.md audit).
        "settings-storage-locked" to { asPlace(Place.Settings) { SettingsContent(UserSettings(theme = shooting), versionName = BuildConfig.VERSION_NAME, onBack = null, extraSections = { com.daffyderp.rhylotic.feature.notes.StorageSectionContent(com.daffyderp.rhylotic.core.data.StorageReport(412, 9, 57, 38_400_000, 6_200_000, emptyList(), 2), checked = true, message = null) }) } },
        // An empty note in Read: the line names Write, the control beside it.
        "editor-read-empty" to { EditorContent(SampleData.editorFormatted.copy(body = ""), emptyList(), emptyList(), EditorActions()) },
        // Whole pages (shot on a 3000dp-tall canvas by settingsWhole): Settings as it ships, every
        // section in the app's order, and each state seen in place among the others.
        // Settings → About as the row a person finds above the colophon (the other sections left out so it shows on a phone).
        "settings-about" to { asPlace(Place.Settings) { SettingsContent(UserSettings(theme = shooting), versionName = BuildConfig.VERSION_NAME, onBack = null, extraSections = { com.daffyderp.rhylotic.crash.AboutSectionContent() }) } },
        "page-settings" to { asPlace(Place.Settings) { SettingsContent(UserSettings(theme = shooting), versionName = BuildConfig.VERSION_NAME, onBack = null, extraSections = { allSections() }) } },
        "page-settings-backing-up" to { asPlace(Place.Settings) { SettingsContent(UserSettings(theme = shooting), versionName = BuildConfig.VERSION_NAME, onBack = null, extraSections = { allSections(backupBusy = true, backupStatus = "Saved “Rhylotic backup 2026-12-18.sealed”.") }) } },
        "page-settings-locks-new" to { asPlace(Place.Settings) { SettingsContent(UserSettings(theme = shooting), versionName = BuildConfig.VERSION_NAME, onBack = null, extraSections = { allSections(locksSetUp = false) }) } },
        "page-settings-update-ready" to { asPlace(Place.Settings) { SettingsContent(UserSettings(theme = shooting), versionName = BuildConfig.VERSION_NAME, onBack = null, extraSections = { allSections(update = com.daffyderp.rhylotic.feature.update.UpdateUi.Available(com.daffyderp.rhylotic.feature.update.ReleaseInfo(140, "0.1.140", "Margin comments, an outline you can drag, and version history that shows what changed.", "", 4_000_000))) }) } },
        "page-settings-update-failed" to { asPlace(Place.Settings) { SettingsContent(UserSettings(theme = shooting), versionName = BuildConfig.VERSION_NAME, onBack = null, extraSections = { allSections(update = com.daffyderp.rhylotic.feature.update.UpdateUi.Failed("Couldn't reach GitHub. Check your connection and try again.")) }) } },
        // The writing tools on a wide screen: the open note beside the list, sheets over it as the app shows them.
        "tablet-editor-find-replace" to { asPlace(Place.Notes) { NotesTwoPane(list = { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), showDock = false) }, detail = { EditorContent(SampleData.editorFormatted.copy(formatted = false), SampleData.backlinks, emptyList(), EditorActions(), initialFind = "ferry", initialReplaceOpen = true) }) } },
        "tablet-editor-outline" to { sheetOver({ tabletEditor(SampleWriting.manuscript) }) { com.daffyderp.rhylotic.feature.notes.OutlinePanel(SampleWriting.manuscript, SampleWriting.manuscript.indexOf("The ferry"), {}, { _, _ -> }, {}, {}) } },
        "tablet-editor-version-compare" to { sheetOver({ tabletEditor(SampleWriting.chapterNow) }) { com.daffyderp.rhylotic.feature.notes.VersionHistoryPanel(SampleWriting.versions, SampleWriting.chapterNow, {}, {}, initiallyOpen = 2) } },
        "tablet-editor-comments-sheet" to { sheetOver({ tabletEditor(SampleWriting.chapterNow, SampleWriting.comments) }) { com.daffyderp.rhylotic.feature.notes.CommentsPanel(SampleWriting.comments, SampleWriting.chapterNow, { _, _ -> }, {}, { _, _ -> }, {}) } },
        // The places on a wide screen, as the app draws them.
        "tablet-tasks" to { asPlace(Place.Tasks) { com.daffyderp.rhylotic.feature.notes.TasksContent(com.daffyderp.rhylotic.feature.notes.TasksUi.Ready(SampleData.tasks), today = java.time.LocalDate.of(2026, 12, 18), now = java.time.LocalTime.of(9, 0), actions = com.daffyderp.rhylotic.feature.notes.TasksActions(onBack = null)) } },
        // The editor's slips and sheets on a wide window: one-row find, the table's grid, the picture picker on its line.
        // Research beside the writing column on a wide window: the column keeps its measure.
        "tablet-editor-research-pane" to { EditorContent(SampleData.editorRaw.copy(title = "The storm", body = SampleWriting.chapterNow), emptyList(), emptyList(), EditorActions(), research = SampleManuscript.research, initialResearch = "r1", initialCursor = SampleWriting.chapterNow.indexOf("counted")) },
        "tablet-editor-find-replace-alone" to { EditorContent(SampleData.editorFormatted.copy(formatted = false), SampleData.backlinks, emptyList(), EditorActions(), initialFind = "ferry", initialReplaceOpen = true) },
        "tablet-editor-comments-alone" to { androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { com.daffyderp.rhylotic.feature.notes.CommentsPanel(SampleWriting.comments, SampleWriting.chapterNow, { _, _ -> }, {}, { _, _ -> }, {}) } },
        "tablet-editor-comment-slip" to { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = SampleWriting.chapterNow), emptyList(), emptyList(), EditorActions(), initialCursor = 0, initialCommentDraft = "the light went flat" to SampleWriting.chapterNow.indexOf("the light went flat")) },
        "tablet-editor-table" to { androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { com.daffyderp.rhylotic.feature.notes.TableEditor(com.daffyderp.rhylotic.core.model.MarkdownTable.at(SampleWriting.table, 1)!!.table, isNew = false, onDone = {}, onCancel = {}) } },
        "tablet-editor-image-size" to { androidx.compose.runtime.CompositionLocalProvider(com.daffyderp.rhylotic.feature.notes.LocalAttachments provides SampleAttachments) { EditorContent(SampleData.editorFormatted.copy(formatted = false, body = SampleWriting.withImage), emptyList(), emptyList(), EditorActions(), initialCursor = SampleWriting.withImage.indexOf("![") + 3) } },
        "tablet-web" to { asPlace(Place.Web) { com.daffyderp.rhylotic.feature.web.WebContent(SampleData.webLoaded(), focusId = null, onBack = null) } },
        "tablet-settings" to { asPlace(Place.Settings) { SettingsContent(UserSettings(theme = shooting), versionName = BuildConfig.VERSION_NAME, onBack = null, extraSections = { allSections() }) } },
        "welcome-first-run" to { WelcomeContent(onImport = {}, onStartFresh = {}) },
    )

    @Test fun phone() = shootAll(Size.Phone)

    @Test fun smallPhone() = shootAll(Size.SmallPhone)

    /** Wide screens: the list and the open note side by side. */
    @Test fun tablet() = shootAll(Size.Tablet, only = "tablet-")

    /** Whole pages, top to bottom, in every theme, and again at the largest text size. */
    @Test fun settingsWhole() {
        shootAll(Size.WholePage, only = "page-", dir = "WholePage")
        RuntimeEnvironment.setFontScale(2f)
        try { shootAll(Size.WholePageTall, only = "page-settings", dir = "WholePageLargeText") } finally { RuntimeEnvironment.setFontScale(1f) }
    }

    /** The largest system text size (font scale 2.0): layout faults show here first, in every theme. */
    @Test fun largeText() {
        RuntimeEnvironment.setFontScale(2f)
        try { shootAll(Size.SmallPhone, dir = "LargeText") } finally { RuntimeEnvironment.setFontScale(1f) }
    }

    /** The theme being shot, so Settings shows that theme's swatch as chosen. */
    private var shooting = ThemeChoice.LIGHT

    private fun shootAll(size: Size, themes: List<ThemeChoice> = this.themes, dir: String = size.name, only: String? = null) {
        RuntimeEnvironment.setQualifiers(size.qualifiers)
        for (theme in themes) {
            shooting = theme
            val wanted = screens.filter { (n, _) -> if (only != null) n.startsWith(only) else !n.startsWith("tablet-") && !n.startsWith("page-") }
            for ((name, content) in wanted.filter { s -> System.getenv("SHOTS")?.split(",")?.any { p -> s.first.startsWith(p) } ?: true }) {
                captureRoboImage("build/outputs/roborazzi/$dir/${theme.name.lowercase()}/$name.png") {
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        RhyloticTheme(theme = theme) {
                            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
                        }
                    }
                }
            }
        }
    }
}


/** Styles the editor on screen as if it had focus (Robolectric gives it none), so its cursor's syntax shows. */
@Composable
private fun StyledAsFocused() {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        view.post { com.daffyderp.rhylotic.feature.notes.editor.LiveEditText.attached.forEach { it.isFocusedForStyling = true } }
        onDispose { }
    }
}

/** A generated picture standing in for an attachment: an ink-and-wash harbour (sky, sea, a pier, a lighthouse, a boat). */
object SampleAttachments : com.daffyderp.rhylotic.feature.notes.AttachmentResolver {
    private val file: java.io.File by lazy {
        val bmp = android.graphics.Bitmap.createBitmap(800, 500, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        fun paint(color: Long, stroke: Float = 0f) = android.graphics.Paint().apply {
            this.color = color.toInt(); isAntiAlias = true
            if (stroke > 0f) { style = android.graphics.Paint.Style.STROKE; strokeWidth = stroke; strokeCap = android.graphics.Paint.Cap.ROUND }
        }
        // Sky to horizon, then the sea.
        c.drawRect(0f, 0f, 800f, 300f, android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(0f, 0f, 0f, 300f, 0xFFE9E2D2.toInt(), 0xFFC9D3D6.toInt(), android.graphics.Shader.TileMode.CLAMP)
        })
        c.drawRect(0f, 300f, 800f, 500f, android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(0f, 300f, 0f, 500f, 0xFF8FA4AB.toInt(), 0xFF51666F.toInt(), android.graphics.Shader.TileMode.CLAMP)
        })
        // Low hills on the far shore.
        c.drawPath(android.graphics.Path().apply {
            moveTo(0f, 300f); quadTo(140f, 250f, 280f, 285f); quadTo(400f, 262f, 520f, 292f); lineTo(520f, 300f); close()
        }, paint(0xFF9AA79E))
        // The pier running out from the right.
        c.drawRect(470f, 318f, 800f, 334f, paint(0xFF3B3430))
        for (x in listOf(500f, 560f, 620f, 680f, 740f)) c.drawRect(x, 334f, x + 8f, 380f, paint(0xFF3B3430))
        // Lighthouse at the pier's end: tower, a red band, the lamp room.
        c.drawPath(android.graphics.Path().apply { moveTo(690f, 318f); lineTo(700f, 150f); lineTo(740f, 150f); lineTo(750f, 318f); close() }, paint(0xFFF4EFE6))
        c.drawRect(694f, 220f, 746f, 244f, paint(0xFFA4473A))
        c.drawRect(696f, 128f, 744f, 150f, paint(0xFF3B3430))
        c.drawCircle(720f, 139f, 7f, paint(0xFFF0C46A))
        c.drawPath(android.graphics.Path().apply { moveTo(692f, 128f); lineTo(720f, 104f); lineTo(748f, 128f); close() }, paint(0xFF3B3430))
        // A small boat with a sail, and a few strokes of swell.
        c.drawPath(android.graphics.Path().apply { moveTo(190f, 372f); lineTo(330f, 372f); lineTo(306f, 396f); lineTo(212f, 396f); close() }, paint(0xFF3B3430))
        c.drawLine(262f, 372f, 262f, 262f, paint(0xFF3B3430, 4f))
        c.drawPath(android.graphics.Path().apply { moveTo(266f, 270f); lineTo(266f, 364f); lineTo(326f, 364f); close() }, paint(0xFFF4EFE6))
        val swell = paint(0xFFD7DFE1, 3f)
        for ((x, y) in listOf(80f to 430f, 380f to 452f, 560f to 420f, 140f to 470f, 640f to 470f)) c.drawLine(x, y, x + 70f, y, swell)
        java.io.File.createTempFile("harbour", ".png").apply { outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }
    override fun file(id: String) = if (id == "harbour") file else null
    override fun open(id: String) {}
}

/** The open note in Write beside the list, as a tablet shows it. */
@Composable
private fun tabletEditor(body: String, comments: List<com.daffyderp.rhylotic.core.model.NoteComment> = emptyList()) =
    asPlace(Place.Notes) {
        NotesTwoPane(
            list = { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), showDock = false) },
            detail = { EditorContent(SampleData.editorRaw.copy(title = "The storm", body = body), emptyList(), emptyList(), EditorActions(), comments = comments, initialCursor = 0) },
        )
    }

/**
 * A sheet as RhySheet draws it (which a composable screenshot can't capture, being a window of its
 * own): [behind] under the sheet's scrim, and [content] on grained paper rising from the bottom,
 * 28 dp corners and a gilt grabber, at most 640 dp wide (centred on a tablet).
 */
@Composable
private fun sheetOver(behind: @Composable () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val p = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        behind()
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background((if (p.dark) androidx.compose.ui.graphics.Color.Black else p.shadow).copy(alpha = if (p.dark) 0.55f else 0.36f)))
        androidx.compose.foundation.layout.Column(
            Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(top = 72.dp).widthIn(max = 640.dp).fillMaxWidth()
                .background(if (p.dark) p.raised else p.page, com.daffyderp.rhylotic.core.designsystem.RhyShapes.sheet),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        ) {
            androidx.compose.foundation.layout.Box(
                Modifier.padding(top = 12.dp, bottom = 10.dp).size(width = 36.dp, height = 4.dp)
                    .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(p.gilt.copy(alpha = 0.5f), p.gilt, p.gilt.copy(alpha = 0.5f))), com.daffyderp.rhylotic.core.designsystem.RhyShapes.pill),
            )
            androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun Modifier.androidxBackground(): Modifier = this.then(androidx.compose.ui.Modifier.background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)))

/** A place as the app draws it: the screen with the dock (and its New note, four ways) under it. */
@Composable
private fun asPlace(place: Place, fanOpen: Boolean = false, content: @Composable () -> Unit) =
    com.daffyderp.rhylotic.feature.notes.PlaceLayout(
        place, onPlace = {}, initialFanOpen = fanOpen,
        // The same factory every place in the app uses, so the shots can't drift from it.
        primary = com.daffyderp.rhylotic.feature.notes.newNoteDockPrimary(onNew = {}, onVoice = {}, onPhoto = {}, onTemplate = {}, onCapture = {}),
        content = content,
    )

/** Writing-shaped sample text for the section 2 screens: a chapter, its versions, comments, a table. */
object SampleWriting {
    val manuscript = """
        # Part One

        ## The harbour
        The town had one road down to the water and three ways back up.

        ## The ferry
        Nobody took the ferry in winter except Ada, and she paid in eggs.

        # Part Two

        ## Letters
        The first letter came folded into a seed packet.

        ## The storm
        By noon the light went flat and the gulls came inland.
    """.trimIndent()

    val chapterNow = """
        By noon the light went flat and the gulls came inland. Ada closed the shutters on the sea side first.

        The ferry did not run. She counted the eggs twice and wrote the number on the back of the letter.

        That night the harbour lamps went out one by one, as if someone were walking along the wall.
    """.trimIndent()

    /** A chapter long enough to scroll, ending mid-sentence where the writer is drafting. */
    val draftToTheEnd = chapterNow + "\n\n" + """
        In the morning the wall was wet to the top stones and the boats lay on their sides in the mud.

        Ada walked the length of the quay with the letter in her pocket, past the net sheds and the closed café.

        The pilot's house had its door open. Inside, a kettle was ticking on the stove and nobody answered.

        She waited on the step until the church struck nine, then went in and set the eggs on the table.

        The letter said the ferry would run again on Thursday, if the wind dropped, and that her father
    """.trimIndent()

    private val chapterThen = """
        By noon the sky was grey and the gulls came inland.

        The storm reached the island before dark.

        The ferry did not run. She counted the eggs and wrote the number down.
    """.trimIndent()

    val versions = listOf(
        com.daffyderp.rhylotic.core.model.NoteVersion(3, "n", "The storm", chapterNow.substringBefore("\n\nThat night"), savedAt = 1_766_150_000_000),
        com.daffyderp.rhylotic.core.model.NoteVersion(2, "n", "The storm", chapterThen, savedAt = 1_766_100_000_000),
        com.daffyderp.rhylotic.core.model.NoteVersion(1, "n", "The storm", "By noon the sky was grey.", savedAt = 1_766_000_000_000),
    )

    val comments = listOf(
        com.daffyderp.rhylotic.core.model.NoteComment(1, "n", "the light went flat", 8, "Too plain? Try the colour of the water instead.", createdAt = 1_766_120_000_000),
        com.daffyderp.rhylotic.core.model.NoteComment(2, "n", "counted the eggs twice", 130, "Plant this in chapter two, when she sells them.", createdAt = 1_766_130_000_000),
        com.daffyderp.rhylotic.core.model.NoteComment(3, "n", "the storm reached the island", 0, "Cut — said already.", createdAt = 1_766_000_000_000),
        com.daffyderp.rhylotic.core.model.NoteComment(4, "n", "harbour lamps", 220, "Lovely. Keep.", createdAt = 1_766_140_000_000, resolvedAt = 1_766_145_000_000),
    )

    val table = """
        | Chapter | Words | POV | Status |
        |:--|--:|:--|:-:|
        | The harbour | 3,200 | Ada | done |
        | The ferry | 2,450 | Ada | draft |
        | Letters | 1,980 | Tom | draft |
        | The storm | 1,120 | Ada | notes |
    """.trimIndent()

    /** The quick switcher's notes (id, title), newest first, and its commands as MainActivity offers them. */
    val switcherNotes = listOf("n1" to "The crossing", "s2" to "The storm", "n3" to "Character notes", "n6" to "Harbour research", "s5" to "Ferry timetable", "n2" to "Letters to send", "s7" to "2026-12-19")
    val commands = listOf(
        com.daffyderp.rhylotic.feature.notes.PaletteCommand("New note", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Add, "Ctrl N") {},
        com.daffyderp.rhylotic.feature.notes.PaletteCommand("Search every note", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Search, "Ctrl Shift F") {},
        com.daffyderp.rhylotic.feature.notes.PaletteCommand("Today’s note", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Calendar, "Ctrl D") {},
        com.daffyderp.rhylotic.feature.notes.PaletteCommand("Quick capture", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Scan) {},
        com.daffyderp.rhylotic.feature.notes.PaletteCommand("Tasks", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Tasks) {},
        com.daffyderp.rhylotic.feature.notes.PaletteCommand("Settings", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Settings) {},
        com.daffyderp.rhylotic.feature.notes.PaletteCommand("Saved search: #chapter-3 has:task", com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Star) {},
    )

    /** Today and the three days before written on: "312 words today · 4-day streak". */
    fun stats(): com.daffyderp.rhylotic.feature.notes.editor.WritingStats {
        val d = java.time.LocalDate.now()
        return com.daffyderp.rhylotic.feature.notes.editor.WritingStats(mutableMapOf(d to 312, d.minusDays(1) to 640, d.minusDays(2) to 205, d.minusDays(3) to 980))
    }

    /** A short note about the crossing, named in plain words by two others (unlinked mentions). */
    val ferryLine = "Mara crosses at night. The ferry is the only way over in winter, and the pilot owes her father."
    val mentions = listOf(
        com.daffyderp.rhylotic.core.data.NotesRepository.Mention("n2", "Letters to send", listOf(40..51), listOf("…ask the editor whether The crossing should open with the storm…")),
        com.daffyderp.rhylotic.core.data.NotesRepository.Mention("n6", "Harbour research", listOf(12..23, 90..101), listOf("…the timings in The crossing assume a spring tide…", "…check The crossing against the 1962 timetable…")),
    )

    /** A note that links one paragraph of "The storm" by its block id. */
    val withBlockRef = "Ada's count of the eggs matters later; see [[The storm#^eggs1]] for where it is planted.\n\nThe ferry scene follows it."
    val lookup = com.daffyderp.rhylotic.feature.notes.NoteLookup { t ->
        if (t == "The storm") com.daffyderp.rhylotic.feature.notes.EmbeddedNoteText("The storm", chapterNow.replace("on the back of the letter.", "on the back of the letter. ^eggs1")) else null
    }

    val withImage = "Morning on the north shore, before the ferry.\n\n![The harbour in March|75](att:harbour)\n\nThe lamps along the wall were still lit when the boat came in."

    /** Underline and the highlight colours, for the format bar's screenshots. */
    val formatted = """
        # Harbour notes

        The boats went out at <u>low tide</u>, which nobody had done since the storm.

        - ==Nets== mended on the quay
        - <mark class="green">Lamps</mark> trimmed and filled
        - <mark class="blue">Charts</mark> checked against the new buoys
        - <mark class="pink">Bread</mark> for three days, <mark class="purple">tea</mark> for a week

        1. Leave on the ebb
        2. Round the point by noon
    """.trimIndent()

    /** The Insert menu's blocks as Read sets them: a folded toggle, a typeset equation, a link card. */
    val inserted = """
        # Harbour notes

        The tide table for the week, and what to take.

        > [!toggle]- Packing list
        > Rope, two lamps, bread for three days.

        $$
        h(t) = A \cos(\omega t + \varphi)
        $$

        > [!link] [Tide tables for the south coast](https://example.org/tides)
        > Times and heights of high and low water for every harbour, a week ahead.

        Leave on the ebb.
    """.trimIndent()

    /** A few strokes for the sketch sheet's screenshot: a hill, a boat, the sun. */
    val sketch = com.daffyderp.rhylotic.core.model.Sketch(400f, 300f, listOf(
        com.daffyderp.rhylotic.core.model.Sketch.Stroke(com.daffyderp.rhylotic.core.model.Sketch.Tool.PEN, 0xFF1D1A15.toInt(), 6f, (0..20).map { i -> com.daffyderp.rhylotic.core.model.Sketch.Point(20f + i * 18f, 220f - kotlin.math.sin(i / 20.0 * Math.PI).toFloat() * 70f, 0.4f + i / 40f) }),
        com.daffyderp.rhylotic.core.model.Sketch.Stroke(com.daffyderp.rhylotic.core.model.Sketch.Tool.PEN, 0xFF2F5BA8.toInt(), 6f, listOf(com.daffyderp.rhylotic.core.model.Sketch.Point(140f, 250f), com.daffyderp.rhylotic.core.model.Sketch.Point(260f, 250f), com.daffyderp.rhylotic.core.model.Sketch.Point(240f, 272f), com.daffyderp.rhylotic.core.model.Sketch.Point(160f, 272f), com.daffyderp.rhylotic.core.model.Sketch.Point(140f, 250f))),
        com.daffyderp.rhylotic.core.model.Sketch.Stroke(com.daffyderp.rhylotic.core.model.Sketch.Tool.HIGHLIGHTER, 0xFFC9962E.toInt(), 26f, (0..24).map { i -> com.daffyderp.rhylotic.core.model.Sketch.Point(320f + 30f * kotlin.math.cos(i / 24.0 * 2 * Math.PI).toFloat(), 70f + 30f * kotlin.math.sin(i / 24.0 * 2 * Math.PI).toFloat()) }),
    ))

    val footnoted = """
        The island had no doctor, only a ferry timetable and ==a cupboard of remedies== that Ada kept locked.[^1] Nobody asked where the key was.[^2]

        > [!note] Research
        > Check what a 1920s ferry cost in eggs.

        [^1]: Her grandmother's, according to the parish book.
        [^2]: It was in the teapot.
    """.trimIndent()
}

/** Every Settings section below the theme and font, in the order MainActivity adds them; one state can differ. */
@Composable
private fun allSections(
    backupBusy: Boolean = false,
    backupStatus: String? = null,
    locksSetUp: Boolean = true,
    update: com.daffyderp.rhylotic.feature.update.UpdateUi = com.daffyderp.rhylotic.feature.update.UpdateUi.Idle,
) {
    BackupSectionContent(
        // A fixed time, so every theme's shot says the same thing.
        BackupSettings(folderUri = "content://x", folderName = "Rhylotic backups", autoDaily = true, hasPassword = true, lastBackupAt = 1_797_634_800_000),
        status = backupStatus, busy = backupBusy, actions = BackupActions(),
    )
    ImportSectionContent(onImport = {})
    com.daffyderp.rhylotic.feature.update.UpdateSectionContent(update)
    com.daffyderp.rhylotic.feature.notes.LockedNotesSectionContent(setUp = locksSetUp, appLockOn = false, fingerprintOn = false, fingerprintAvailable = true, hasRecoveryKey = locksSetUp, message = null)
    com.daffyderp.rhylotic.feature.notes.StorageSectionContent(com.daffyderp.rhylotic.core.data.StorageReport(412, 9, 57, 38_400_000, 6_200_000, emptyList(), 0), checked = true, message = null)
    com.daffyderp.rhylotic.feature.notes.ActivityLink {}
    com.daffyderp.rhylotic.crash.AboutSectionContent()
}
