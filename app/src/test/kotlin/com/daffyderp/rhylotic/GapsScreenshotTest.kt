package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createComposeRule
import com.daffyderp.rhylotic.core.data.importer.MarkdownVault
import com.daffyderp.rhylotic.core.data.importer.MdProblem
import com.daffyderp.rhylotic.core.data.importer.VaultPreview
import com.daffyderp.rhylotic.core.data.importer.VaultReport
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.core.model.UserSettings
import com.daffyderp.rhylotic.feature.backup.MarkdownImportDialogs
import com.daffyderp.rhylotic.feature.backup.VaultStep
import com.daffyderp.rhylotic.feature.notes.Place
import com.daffyderp.rhylotic.feature.settings.SettingsContent
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The screens added for section 4's gaps (Markdown and Obsidian import, attachments, statistics,
 * note reminders), shot on their own so this file, not the shared ScreenshotTest, carries them.
 * Paper on a phone by default; GAPS_THEMES=all adds Ink and Lamplight, GAPS_LARGE=1 the 2.0× text
 * size on a 360 dp phone. SHOTS=prefix,… narrows to some screens, as for ScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class GapsScreenshotTest {
    private val phone = "w411dp-h891dp-normal-long-notround-port-hdpi"
    private val small = "w360dp-h640dp-normal-notlong-notround-port-hdpi"
    private val themes get() = if (System.getenv("GAPS_THEMES") == "all") listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT) else listOf(ThemeChoice.LIGHT)
    private fun wanted(name: String) = System.getenv("SHOTS")?.split(",")?.any { name.startsWith(it) } ?: true

    private val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
        "gaps-settings-import" to {
            // Settings scrolled to its import cards: Libraries 2, and Markdown and Obsidian beside it.
            asPlace(Place.Settings) {
                androidx.compose.foundation.layout.Column(
                    Modifier.fillMaxSize().gutter(),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(com.daffyderp.rhylotic.core.designsystem.Rhy.spacing.xl),
                ) {
                    com.daffyderp.rhylotic.feature.backup.ImportSectionContent(onImport = {})
                    com.daffyderp.rhylotic.feature.backup.MarkdownImportSectionContent(onImport = {})
                    com.daffyderp.rhylotic.feature.notes.StorageSectionContent(SampleGaps.storage, checked = false, message = null)
                }
            }
        },
        "gaps-attachments" to { com.daffyderp.rhylotic.feature.notes.AttachmentsContent(SampleGaps.library, resolver = SampleAttachments) },
        "gaps-attachments-unused" to { com.daffyderp.rhylotic.feature.notes.AttachmentsContent(SampleGaps.library, resolver = SampleAttachments, initialFilter = com.daffyderp.rhylotic.feature.notes.AttachmentFilter.Unused) },
        "gaps-attachments-rename" to { com.daffyderp.rhylotic.feature.notes.AttachmentsContent(SampleGaps.library, resolver = SampleAttachments, initialRenaming = "harbour") },
        "gaps-attachments-note" to { com.daffyderp.rhylotic.feature.notes.AttachmentsContent(SampleGaps.library, scopeNote = "n1" to "The harbour at dusk", resolver = SampleAttachments) },
        "gaps-attachments-empty" to { com.daffyderp.rhylotic.feature.notes.AttachmentsContent(com.daffyderp.rhylotic.core.data.AttachmentLibrary(emptyList(), 0)) },
        "gaps-statistics" to { com.daffyderp.rhylotic.feature.notes.StatisticsContent(SampleGaps.statistics) },
        "gaps-statistics-day" to { com.daffyderp.rhylotic.feature.notes.StatisticsContent(SampleGaps.statistics, initialSelected = SampleGaps.today.minusDays(9)) },
        "gaps-statistics-empty" to { com.daffyderp.rhylotic.feature.notes.StatisticsContent(com.daffyderp.rhylotic.feature.notes.Statistics.from(com.daffyderp.rhylotic.feature.notes.editor.WritingStats(), SampleGaps.today, emptyList(), emptyList(), emptyList())) },
        "gaps-reminder-slip" to { com.daffyderp.rhylotic.feature.notes.EditorContent(SampleData.editorFormatted.copy(formatted = false), SampleData.backlinks, emptyList(), com.daffyderp.rhylotic.feature.notes.EditorActions(), initialReminderOpen = true) },
        "gaps-reminder-header" to { com.daffyderp.rhylotic.feature.notes.EditorContent(SampleData.editorFormatted.copy(body = SampleGaps.reminderBody(SampleData.editorFormatted.body)), SampleData.backlinks, emptyList(), com.daffyderp.rhylotic.feature.notes.EditorActions()) },
        "gaps-reminder-card" to {
            androidx.compose.runtime.CompositionLocalProvider(com.daffyderp.rhylotic.feature.notes.LocalNoteReminders provides SampleGaps.cardReminders()) {
                com.daffyderp.rhylotic.feature.notes.NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), com.daffyderp.rhylotic.feature.notes.NotesListActions())
            }
        },
    )

    @Test fun screens() {
        for (large in listOfNotNull(false, if (System.getenv("GAPS_LARGE") == "1") true else null)) {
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

/** Dialogs live in their own window, so they are captured as whole screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class GapsDialogScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private val phone = "w411dp-h891dp-normal-long-notround-port-hdpi"
    private val themes get() = if (System.getenv("GAPS_THEMES") == "all") listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT) else listOf(ThemeChoice.LIGHT)
    private fun wanted(name: String) = System.getenv("SHOTS")?.split(",")?.any { name.startsWith(it) } ?: true

    private val vault = MarkdownVault("Garden vault", true, emptyList(), emptyList(), emptyList(), emptyList())
    private val problems = listOf(
        MdProblem("Broken/Café notes.md", "Not UTF-8; read as Western (Windows-1252) text."),
        MdProblem("Broken/Unclosed.md", "Its front matter never closes; kept as text."),
        MdProblem("Broken/Binary.md", "Not readable as text; kept as an attachment."),
    )
    private val dialogs: List<Pair<String, VaultStep>> = listOf(
        "gaps-md-preview" to VaultStep.Preview(vault, VaultPreview("Garden vault", true, 214, 12, 57, 0, problems)),
        "gaps-md-report" to VaultStep.Done(VaultReport("Garden vault", 207, 3, 4, 13, 57, problems, "f")),
    )

    @Test fun importDialogs() {
        RuntimeEnvironment.setQualifiers(phone)
        compose.mainClock.autoAdvance = false
        var theme by mutableStateOf(ThemeChoice.LIGHT)
        var step by mutableStateOf<VaultStep>(VaultStep.Idle)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                RhyloticTheme(theme = theme) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { MarkdownImportDialogs(step) } }
            }
        }
        for (t in themes) for ((name, s) in dialogs.filter { wanted(it.first) }) {
            theme = t; step = s
            repeat(3) { compose.mainClock.advanceTimeBy(400); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
            captureScreenRoboImage("build/outputs/roborazzi/Phone/${t.name.lowercase()}/$name.png")
        }
    }
}

/** The page's gutter, as Settings sets its cards. */
@Composable
private fun Modifier.gutter(): Modifier {
    val s = com.daffyderp.rhylotic.core.designsystem.Rhy.spacing
    return this.then(Modifier.padding(horizontal = s.gutter, vertical = s.xl))
}

/** Sample data for the gaps screens. */
object SampleGaps {
    private fun att(id: String, name: String, mime: String, size: Long, day: Int) = com.daffyderp.rhylotic.core.data.Attachment(id, name, mime, size, java.time.LocalDate.of(2026, 12, day).atTime(10, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())
    private fun use(id: String, title: String, trashed: Boolean = false) = com.daffyderp.rhylotic.core.data.NoteUse(id, title, trashed)
    val library = com.daffyderp.rhylotic.core.data.AttachmentLibrary(
        listOf(
            com.daffyderp.rhylotic.core.data.AttachmentUse(att("harbour", "The harbour at dusk.png", "image/png", 1_240_000, 18), listOf(use("n1", "The harbour at dusk"), use("n2", "Chapter 3: The crossing")), false),
            com.daffyderp.rhylotic.core.data.AttachmentUse(att("voice", "Voice note 14 Dec.m4a", "audio/mp4", 412_000, 14), listOf(use("n3", "Ideas for the ending")), false),
            com.daffyderp.rhylotic.core.data.AttachmentUse(att("tides", "Tide table, winter 1962.pdf", "application/pdf", 86_000, 9), listOf(use("n1", "The harbour at dusk"), use("n4", "Old research", trashed = true)), false),
            com.daffyderp.rhylotic.core.data.AttachmentUse(att("scan", "IMG_2041.jpg", "image/jpeg", 2_900_000, 2), emptyList(), false),
        ),
        lockedUnchecked = 0,
    )
    val today: java.time.LocalDate = java.time.LocalDate.of(2026, 12, 19)
    /** Reminders relative to the real clock (the header and cards read "Tomorrow" from now). */
    fun reminderBody(body: String) = com.daffyderp.rhylotic.core.model.NoteReminders.write(body, com.daffyderp.rhylotic.core.model.NoteReminder(java.time.LocalDate.now().plusDays(1).atTime(9, 0), com.daffyderp.rhylotic.core.model.ReminderRepeat.WEEK))
    fun cardReminders() = mapOf(
        SampleData.summaries[0].id to com.daffyderp.rhylotic.core.model.NoteReminder(java.time.LocalDate.now().plusDays(1).atTime(9, 0)),
        SampleData.summaries[2].id to com.daffyderp.rhylotic.core.model.NoteReminder(java.time.LocalDate.now().minusDays(1).atTime(18, 0)),
    )
    val statistics: com.daffyderp.rhylotic.feature.notes.Statistics by lazy {
        val w = com.daffyderp.rhylotic.feature.notes.editor.WritingStats()
        val pattern = listOf(420, 610, 0, 380, 905, 1210, 260, 0, 0, 540, 720, 330, 1480, 0, 610, 250, 0, 390, 860, 1020, 640, 0, 120, 700, 950, 0, 430, 880, 560, 312)
        pattern.forEachIndexed { i, n -> w.record(0, n, today.minusDays((pattern.size - 1 - i).toLong())) }
        for (d in 40L..51L) w.record(0, 300, today.minusDays(d))
        val folders = listOf(
            com.daffyderp.rhylotic.core.model.Folder("novel", "Novel drafts", null, 0, 0), com.daffyderp.rhylotic.core.model.Folder("ch", "Chapter notes", "novel", 0, 0),
            com.daffyderp.rhylotic.core.model.Folder("garden", "Garden journal", null, 0, 0), com.daffyderp.rhylotic.core.model.Folder("daily", "Daily", null, 0, 0),
        )
        val notes = List(40) { "ch" to 1200 } + List(12) { "novel" to 900 } + List(30) { "garden" to 240 } + List(60) { "daily" to 110 } + List(9) { null to 300 }
        com.daffyderp.rhylotic.feature.notes.Statistics.from(w, today, notes, folders, listOf(
            com.daffyderp.rhylotic.feature.notes.ManuscriptWords("m1", "The Crossing", 58_640, 90_000),
            com.daffyderp.rhylotic.feature.notes.ManuscriptWords("m2", "Winter stories", 12_310, 0),
        ))
    }
    val storage = com.daffyderp.rhylotic.core.data.StorageReport(notes = 214, trashed = 3, attachments = 57, attachmentBytes = 38_400_000, databaseBytes = 2_100_000, unused = emptyList(), lockedUnchecked = 0)
}

/** A place with its dock, as the app draws it. */
@Composable
private fun asPlace(place: Place, content: @Composable () -> Unit) =
    com.daffyderp.rhylotic.feature.notes.PlaceLayout(
        place, onPlace = {},
        primary = com.daffyderp.rhylotic.feature.notes.newNoteDockPrimary(onNew = {}, onVoice = {}, onPhoto = {}, onTemplate = {}, onCapture = {}),
        content = content,
    )
