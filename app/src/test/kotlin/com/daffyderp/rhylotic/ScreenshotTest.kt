package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.offset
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
    }

    private val themes = listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT)
    private val gardenData by lazy { SampleGarden.data() }

    val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
        "notes-list" to { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions()) },
        "notes-backup-nudge" to { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), banner = { com.daffyderp.rhylotic.feature.backup.BackupNudgeContent("Last backup 3 weeks ago.", "Back up now", {}, {}) }) },
        "notes-selecting" to { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), initialSelection = listOf(SampleData.summaries[1].id, SampleData.summaries[2].id)) },
        "notes-tag-filter" to { NotesListContent(SampleData.tagFiltered, SampleData.paged(SampleData.summaries.filter { "garden" in it.tags }), NotesListActions()) },
        "tag-sheet" to { TagSheetContent(SampleData.tags, selected = "garden", onPick = {}, onRename = {}) },
        "search-results" to { NotesListContent(SampleData.searching, SampleData.paged(SampleData.searchResults), NotesListActions(), initialSearchOpen = true) },
        "search-recent" to { NotesListContent(SampleData.recent, SampleData.paged(SampleData.summaries), NotesListActions(), initialSearchOpen = true) },
        "search-scoped" to { NotesListContent(SampleData.scoped, SampleData.paged(SampleData.searchResults.take(1)), NotesListActions(), initialSearchOpen = true) },
        "web" to { com.daffyderp.rhylotic.feature.web.WebContent(SampleData.webLoaded(), focusId = null) },
        "web-around-note" to { com.daffyderp.rhylotic.feature.web.WebContent(SampleData.webLoaded(), focusId = "w1") },
        "web-empty" to { com.daffyderp.rhylotic.feature.web.WebContent(com.daffyderp.rhylotic.feature.web.WebLoad.Loaded(com.daffyderp.rhylotic.core.data.WebGraph(emptyList(), emptyList()), com.daffyderp.rhylotic.feature.web.ForceLayout(0, emptyList())), focusId = null) },
        "web-loading" to { com.daffyderp.rhylotic.feature.web.WebContent(com.daffyderp.rhylotic.feature.web.WebLoad.Loading, focusId = null) },
        "notes-loading" to { NotesListContent(SampleData.listLoading, SampleData.paged(emptyList()), NotesListActions()) },
        "notes-empty-first-run" to { NotesListContent(SampleData.listEmpty, SampleData.paged(emptyList()), NotesListActions()) },
        "search-no-results" to { NotesListContent(SampleData.searchNoResults, SampleData.paged(emptyList()), NotesListActions(), initialSearchOpen = true) },
        "editor-find" to { EditorContent(SampleData.editorFormatted.copy(formatted = false), SampleData.backlinks, emptyList(), EditorActions(), initialFind = "the") },
        "editor-paste-link" to { androidx.compose.foundation.layout.Column { com.daffyderp.rhylotic.feature.notes.PasteLinkBar("example.com/seeds/heirloom-tomatoes", {}, {}) } },
        "editor-goal" to { EditorContent(SampleData.editorFormatted.copy(body = "---\ngoal: 100\n---\n" + SampleData.editorFormatted.body), SampleData.backlinks, emptyList(), EditorActions()) },
        "editor-formatted" to { EditorContent(SampleData.editorFormatted, SampleData.backlinks, emptyList(), EditorActions()) },
        "editor-image" to {
            CompositionLocalProvider(LocalAttachments provides SampleAttachments) {
                EditorContent(
                    SampleData.editorFormatted.copy(body = "Pressed this one in October.\n\n![A fern frond](att:fern)\n\nThe frond is about 30 cm."),
                    emptyList(), emptyList(), EditorActions(),
                )
            }
        },
        "editor-link-autocomplete" to {
            val body = "Moved the foxgloves. See [[Se"
            EditorContent(
                SampleData.editorRaw.copy(body = body),
                emptyList(), emptyList(),
                EditorActions(suggestTitles = { listOf("Seed list", "Seed swap 2026", "Sweet pea trial") }),
                initialCursor = body.length,
            )
        },
        "editor-embed" to {
            CompositionLocalProvider(
                LocalNoteLookup provides com.daffyderp.rhylotic.feature.notes.NoteLookup { t ->
                    if (t == "Seed list") com.daffyderp.rhylotic.feature.notes.EmbeddedNoteText("Seed list", "- Foxglove\n- Sweet pea\n- Nasturtium") else null
                },
            ) {
                EditorContent(
                    SampleData.editorFormatted.copy(body = "Sowing this weekend:\n\n![[Seed list]]\n\nAnd the plan:\n\n![[Spring plan]]"),
                    emptyList(), emptyList(), EditorActions(),
                )
            }
        },
        "editor-cover" to {
            CompositionLocalProvider(LocalAttachments provides SampleAttachments) {
                EditorContent(
                    SampleData.editorFormatted.copy(body = "---\ncover: att:fern\n---\nPressed in October; the frond is about 30 cm.\n\n## Where\nNorth bed, by the wall."),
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
        "tasks" to { com.daffyderp.rhylotic.feature.notes.TasksContent(com.daffyderp.rhylotic.feature.notes.TasksUi.Ready(SampleData.tasks), today = java.time.LocalDate.of(2026, 12, 18), now = java.time.LocalTime.of(9, 0)) },
        "tasks-calendar" to { com.daffyderp.rhylotic.feature.notes.TasksContent(com.daffyderp.rhylotic.feature.notes.TasksUi.Ready(SampleData.tasks), today = java.time.LocalDate.of(2026, 12, 18), initialCalendar = true, now = java.time.LocalTime.of(9, 0)) },
        "tasks-empty" to { com.daffyderp.rhylotic.feature.notes.TasksContent(com.daffyderp.rhylotic.feature.notes.TasksUi.Ready(emptyList()), today = java.time.LocalDate.of(2026, 12, 18)) },
        "tasks-loading" to { com.daffyderp.rhylotic.feature.notes.TasksContent(com.daffyderp.rhylotic.feature.notes.TasksUi.Loading) },
        "task-sheet" to { androidx.compose.foundation.layout.Column { com.daffyderp.rhylotic.feature.notes.TaskSheetContent(SampleData.tasks.first { it.id == "fern01" }, java.time.LocalDate.of(2026, 12, 18), com.daffyderp.rhylotic.feature.notes.TasksActions(), onDone = {}) } },
        "capture" to { com.daffyderp.rhylotic.feature.notes.CaptureContent("Knife intake\nMrs. Ortiz, paring knife, chipped tip", false, listOf(com.daffyderp.rhylotic.feature.notes.CaptureItemUi("Photo 1.jpg", "image/jpeg"), com.daffyderp.rhylotic.feature.notes.CaptureItemUi("Voice note.m4a", "audio/mp4", 42_000)), null, null, com.daffyderp.rhylotic.feature.notes.CaptureActions()) },
        "capture-recording" to { com.daffyderp.rhylotic.feature.notes.CaptureContent("", false, emptyList(), 17_000, null, com.daffyderp.rhylotic.feature.notes.CaptureActions()) },
        "capture-task" to { com.daffyderp.rhylotic.feature.notes.CaptureContent("Call the supplier about whetstones", true, emptyList(), null, null, com.daffyderp.rhylotic.feature.notes.CaptureActions()) },
        "activity" to {
            val base = java.time.LocalDate.of(2026, 12, 18).atTime(9, 0).atZone(java.time.ZoneId.of("America/Chicago")).toInstant().toEpochMilli()
            val h = 3_600_000L
            com.daffyderp.rhylotic.feature.notes.ActivityContent(
                listOf(
                    com.daffyderp.rhylotic.core.data.ActivityEntry(7, base + 5 * h, com.daffyderp.rhylotic.core.data.ActivityKind.BACKED_UP, null, "Rhylotic backup 2026-12-18.sealed", null),
                    com.daffyderp.rhylotic.core.data.ActivityEntry(6, base + 4 * h, com.daffyderp.rhylotic.core.data.ActivityKind.EDITED, "n1", "The north bed", null),
                    com.daffyderp.rhylotic.core.data.ActivityEntry(5, base + 2 * h, com.daffyderp.rhylotic.core.data.ActivityKind.TRASHED, "n2", "Old idea", null),
                    com.daffyderp.rhylotic.core.data.ActivityEntry(4, base + h, com.daffyderp.rhylotic.core.data.ActivityKind.CREATED, "n3", "Knife intake", null),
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
        "tablet-two-pane" to { NotesTwoPane(list = { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions()) }, detail = { EditorContent(SampleData.editorFormatted, SampleData.backlinks, emptyList(), EditorActions()) }) },
        "tablet-no-note" to { NotesTwoPane(list = { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions()) }, detail = null) },
        "trash" to { com.daffyderp.rhylotic.feature.notes.TrashContent(SampleData.trashed, SampleData.folders) },
        "trash-empty" to { com.daffyderp.rhylotic.feature.notes.TrashContent(emptyList(), emptyList()) },
        "garden" to { com.daffyderp.rhylotic.feature.notes.garden.GardenContent(com.daffyderp.rhylotic.feature.notes.garden.GardenUi.Ready(gardenData), SampleGarden.day, cat = true, southern = false, animate = false, actions = com.daffyderp.rhylotic.feature.notes.garden.GardenActions()) },
        "garden-winter-night" to { com.daffyderp.rhylotic.feature.notes.garden.GardenContent(com.daffyderp.rhylotic.feature.notes.garden.GardenUi.Ready(gardenData), SampleGarden.winterNight, cat = true, southern = false, animate = false, actions = com.daffyderp.rhylotic.feature.notes.garden.GardenActions()) },
        "garden-autumn-rain" to { com.daffyderp.rhylotic.feature.notes.garden.GardenContent(com.daffyderp.rhylotic.feature.notes.garden.GardenUi.Ready(gardenData), SampleGarden.autumnEvening, cat = false, southern = true, animate = false, actions = com.daffyderp.rhylotic.feature.notes.garden.GardenActions()) },
        "garden-card" to { com.daffyderp.rhylotic.feature.notes.garden.GardenContent(com.daffyderp.rhylotic.feature.notes.garden.GardenUi.Ready(gardenData), SampleGarden.day, cat = true, southern = false, animate = false, actions = com.daffyderp.rhylotic.feature.notes.garden.GardenActions(), initialSelected = gardenData.featured.first().id) },
        "garden-empty" to { com.daffyderp.rhylotic.feature.notes.garden.GardenContent(com.daffyderp.rhylotic.feature.notes.garden.GardenUi.Ready(com.daffyderp.rhylotic.core.data.garden.GardenData.EMPTY), SampleGarden.springMorning, cat = true, southern = false, animate = false, actions = com.daffyderp.rhylotic.feature.notes.garden.GardenActions()) },
        "garden-loading" to { com.daffyderp.rhylotic.feature.notes.garden.GardenContent(com.daffyderp.rhylotic.feature.notes.garden.GardenUi.Loading, SampleGarden.day, cat = true, southern = false, animate = false, actions = com.daffyderp.rhylotic.feature.notes.garden.GardenActions()) },
        "garden-failed" to { com.daffyderp.rhylotic.feature.notes.garden.GardenContent(com.daffyderp.rhylotic.feature.notes.garden.GardenUi.Failed("The garden couldn't be planted: disk I/O error."), SampleGarden.day, cat = true, southern = false, animate = false, actions = com.daffyderp.rhylotic.feature.notes.garden.GardenActions()) },
        "settings-storage" to { SettingsContent(UserSettings(), versionName = "0.1.7", extraSections = { com.daffyderp.rhylotic.feature.notes.StorageSectionContent(com.daffyderp.rhylotic.core.data.StorageReport(412, 9, 57, 38_400_000, 6_200_000, listOf(com.daffyderp.rhylotic.core.data.Attachment("a", "a.jpg", "image/jpeg", 2_100_000, 0), com.daffyderp.rhylotic.core.data.Attachment("b", "b.jpg", "image/jpeg", 2_000_000, 0)), 0), checked = true, message = null) }) },
        "settings-garden" to { SettingsContent(UserSettings(), versionName = "0.1.7", extraSections = { com.daffyderp.rhylotic.feature.notes.garden.GardenSettingsContent(shown = true, onShown = {}) }) },
        "settings-locks-new" to { SettingsContent(UserSettings(), versionName = "0.1.7", extraSections = { com.daffyderp.rhylotic.feature.notes.LockedNotesSectionContent(setUp = false, appLockOn = false, fingerprintOn = false, fingerprintAvailable = true, hasRecoveryKey = false, message = null) }) },
        "app-lock" to { com.daffyderp.rhylotic.feature.notes.AppLockGate(error = null, fingerprint = true, onUnlock = {}, onFingerprint = {}, onForgot = {}) },
        "app-lock-wrong" to { com.daffyderp.rhylotic.feature.notes.AppLockGate(error = "That isn't the lock password.", fingerprint = false, onUnlock = {}, onFingerprint = {}, onForgot = {}) },
        "settings-locked-notes" to { SettingsContent(UserSettings(), versionName = "0.1.7", extraSections = { com.daffyderp.rhylotic.feature.notes.LockedNotesSectionContent(setUp = true, appLockOn = true, fingerprintOn = true, fingerprintAvailable = true, hasRecoveryKey = true, message = null); com.daffyderp.rhylotic.feature.notes.ActivityLink {} }) },
        "editor-raw" to { EditorContent(SampleData.editorRaw, emptyList(), emptyList(), EditorActions()) },
        "editor-loading" to { EditorContent(EditorState(loading = true), emptyList(), emptyList(), EditorActions()) },
        "editor-error-missing" to { EditorContent(SampleData.editorMissing, emptyList(), emptyList(), EditorActions()) },
        "settings" to { SettingsContent(UserSettings(), versionName = "0.1.7") },
        "welcome-first-run" to { WelcomeContent(onImport = {}, onStartFresh = {}) },
        "settings-import" to { SettingsContent(UserSettings(), versionName = "0.1.7", extraSections = { ImportSectionContent(onImport = {}) }) },
        "settings-backups" to {
            SettingsContent(UserSettings(), versionName = "0.1.7", extraSections = {
                BackupSectionContent(
                    BackupSettings(folderUri = "content://x", folderName = "Rhylotic backups", autoDaily = true, hasPassword = true, lastBackupAt = System.currentTimeMillis() - 3_600_000),
                    status = "Saved “Rhylotic backup 2026-12-18.sealed”.", busy = false, actions = BackupActions(),
                )
            })
        },
    )

    @Test fun phone() = shootAll(Size.Phone)

    @Test fun smallPhone() = shootAll(Size.SmallPhone)

    /** Wide screens: the list and the open note side by side. */
    @Test fun tablet() = shootAll(Size.Tablet, only = "tablet-")

    /** The largest system text size (font scale 2.0): layout faults show here first. One theme is enough. */
    @Test fun largeText() {
        RuntimeEnvironment.setFontScale(2f)
        try { shootAll(Size.SmallPhone, listOf(ThemeChoice.LIGHT), dir = "LargeText") } finally { RuntimeEnvironment.setFontScale(1f) }
    }

    private fun shootAll(size: Size, themes: List<ThemeChoice> = this.themes, dir: String = size.name, only: String? = null) {
        RuntimeEnvironment.setQualifiers(size.qualifiers)
        for (theme in themes) {
            val wanted = screens.filter { (n, _) -> if (only != null) n.startsWith(only) else !n.startsWith("tablet-") }
            for ((name, content) in wanted.filter { s -> System.getenv("SHOTS")?.let { s.first.startsWith(it) } ?: true }) {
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


/** A generated picture standing in for an attachment: a soft green gradient with a dark stem. */
object SampleAttachments : com.daffyderp.rhylotic.feature.notes.AttachmentResolver {
    private val file: java.io.File by lazy {
        val bmp = android.graphics.Bitmap.createBitmap(800, 500, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(0f, 0f, 800f, 500f, 0xFFDCE6D9.toInt(), 0xFF5E7D63.toInt(), android.graphics.Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, 800f, 500f, p)
        val stem = android.graphics.Paint().apply { color = 0xFF2F4A3A.toInt(); strokeWidth = 10f; isAntiAlias = true }
        c.drawLine(200f, 460f, 620f, 60f, stem)
        for (i in 1..9) {
            val x = 200f + i * 42f; val y = 460f - i * 40f
            c.drawLine(x, y, x - 60f, y - 70f, stem); c.drawLine(x, y, x + 70f, y + 40f, stem)
        }
        java.io.File.createTempFile("fern", ".png").apply { outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }
    override fun file(id: String) = if (id == "fern") file else null
    override fun open(id: String) {}
}

@Composable
private fun Modifier.androidxBackground(): Modifier = this.then(androidx.compose.ui.Modifier.background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)))
