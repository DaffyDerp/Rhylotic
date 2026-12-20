package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import com.daffyderp.rhylotic.core.designsystem.HintIds
import com.daffyderp.rhylotic.core.designsystem.Hints
import com.daffyderp.rhylotic.core.designsystem.LocalHints
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.AppIconChoice
import com.daffyderp.rhylotic.core.model.Customisation
import com.daffyderp.rhylotic.core.model.SwipeAction
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.core.model.UserSettings
import com.daffyderp.rhylotic.feature.notes.CustomiseContent
import com.daffyderp.rhylotic.feature.notes.HelpAndCustomiseSection
import com.daffyderp.rhylotic.feature.notes.HelpContent
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import com.daffyderp.rhylotic.feature.notes.Place
import com.daffyderp.rhylotic.feature.settings.SettingsContent
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The screens this branch adds or changes (themes and accents, app icons, Customise, Help, hints,
 * empty states that teach), on their own so the shared ScreenshotTest doesn't carry them. Paper on a
 * phone; each new theme once, on the notes list; the new pages again at 2.0× text on a 360 dp phone
 * (LargeText). SHOTS=prefix,… narrows them, as for ScreenshotTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MakeItYoursScreenshotTest {
    private val phone = "w411dp-h891dp-normal-long-notround-port-hdpi"
    private val tall = "w411dp-h2000dp-normal-long-notround-port-hdpi"
    private val small = "w360dp-h640dp-normal-notlong-notround-port-hdpi"
    private fun wanted(name: String) = System.getenv("SHOTS")?.split(",")?.any { name.startsWith(it) } ?: true

    private val hintsOn = Hints(emptySet(), enabled = true) {}
    private val custom = Customisation(accents = mapOf("Paper" to "Lapis"), appIcon = AppIconChoice.LAMPLIGHT, swipeLeft = SwipeAction.MOVE, dockOrder = listOf("Notes", "Web", "Tasks", "Settings"), toolbarOrder = listOf("HEADING", "BOLD"), toolbarHidden = setOf("TAG"))

    @Composable
    private fun appearance(theme: ThemeChoice, c: Customisation = custom) = asPlace(Place.Settings) {
        SettingsContent(
            UserSettings(theme = theme, custom = c), versionName = "0.1", onBack = null,
            leadingSections = { HelpAndCustomiseSection(onHelp = {}, onCustomise = {}) },
            appearanceExtra = { AppIconPicker(c.appIcon) {} },
        )
    }

    private val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
        "yours-settings" to { appearance(ThemeChoice.LIGHT) },
        "yours-customise" to { CustomiseContent(custom) },
        "yours-help" to { CompositionLocalProvider(LocalHints provides hintsOn) { HelpContent() } },
        "yours-help-guide" to { HelpContent(initialQuery = "swipe", initialOpen = "customise") },
        "yours-help-none" to { HelpContent(initialQuery = "zebra crossing") },
        "yours-hint-notes" to {
            CompositionLocalProvider(LocalHints provides hintsOn) {
                NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions())
            }
        },
        "yours-empty-blank" to { NotesListContent(SampleData.listEmpty, SampleData.paged(emptyList()), NotesListActions()) },
        "yours-empty-folder" to { NotesListContent(SampleData.list.copy(folderId = SampleData.list.folders.first().id), SampleData.paged(emptyList()), NotesListActions()) },
        "yours-empty-search" to { NotesListContent(SampleData.searchNoResults, SampleData.paged(emptyList()), NotesListActions(), initialSearchOpen = true) },
        "yours-empty-trash" to { com.daffyderp.rhylotic.feature.notes.TrashContent(emptyList(), emptyList()) },
        "yours-empty-tasks" to { asPlace(Place.Tasks) { com.daffyderp.rhylotic.feature.notes.TasksContent(com.daffyderp.rhylotic.feature.notes.TasksUi.Ready(emptyList()), today = java.time.LocalDate.of(2026, 12, 20), actions = com.daffyderp.rhylotic.feature.notes.TasksActions(onBack = null)) } },
    )

    /** One screen in each theme this branch adds: the notes list, so the themes can be compared at a glance. */
    private val newThemes = listOf(ThemeChoice.SEPIA, ThemeChoice.SLATE, ThemeChoice.FOREST, ThemeChoice.MIDNIGHT, ThemeChoice.CONTRAST)

    @Test fun phone() {
        RuntimeEnvironment.setQualifiers(phone)
        for ((name, content) in screens.filter { wanted(it.first) && it.first != "yours-settings" }) shoot("Phone", ThemeChoice.LIGHT, name, content)
        // Each new theme once, on the notes list (with its own accent), and Settings showing it chosen.
        for (t in newThemes) {
            val name = "yours-theme-${t.name.lowercase()}"
            if (wanted(name)) shoot("Phone", t, name) { asPlace(Place.Notes) { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(), showDock = false) } }
        }
    }

    /** Settings and Customise whole, top to bottom (a tall phone). */
    @Test fun wholePages() {
        RuntimeEnvironment.setQualifiers(tall)
        if (wanted("yours-settings")) shoot("Phone", ThemeChoice.LIGHT, "yours-settings") { appearance(ThemeChoice.LIGHT) }
        if (wanted("yours-settings-midnight")) shoot("Phone", ThemeChoice.MIDNIGHT, "yours-settings-midnight") { appearance(ThemeChoice.MIDNIGHT, custom.copy(accents = mapOf("Midnight" to "Moon gold"))) }
        if (wanted("yours-customise-whole")) shoot("Phone", ThemeChoice.LIGHT, "yours-customise-whole") { CustomiseContent(custom) }
        // And at 2.0× on a 360 dp phone, whole.
        RuntimeEnvironment.setQualifiers("w360dp-h2600dp-normal-long-notround-port-hdpi")
        RuntimeEnvironment.setFontScale(2f)
        try {
            if (wanted("yours-settings")) shoot("LargeText", ThemeChoice.LIGHT, "yours-settings-whole") { appearance(ThemeChoice.LIGHT) }
            if (wanted("yours-customise-whole")) shoot("LargeText", ThemeChoice.LIGHT, "yours-customise-whole") { CustomiseContent(custom) }
        } finally { RuntimeEnvironment.setFontScale(1f) }
    }

    /** The new pages at the largest text size on a small phone: nothing clipped, no word broken. */
    @Test fun largeText() {
        RuntimeEnvironment.setQualifiers(small)
        RuntimeEnvironment.setFontScale(2f)
        try {
            for ((name, content) in screens.filter { wanted(it.first) }) shoot("LargeText", ThemeChoice.LIGHT, name, content)
        } finally { RuntimeEnvironment.setFontScale(1f) }
    }

    private fun shoot(dir: String, theme: ThemeChoice, name: String, content: @Composable () -> Unit) {
        captureRoboImage("build/outputs/roborazzi/$dir/${if (theme == ThemeChoice.LIGHT) "light" else theme.name.lowercase()}/$name.png") {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                RhyloticTheme(theme = theme, accents = custom.accents + ("Midnight" to "Moon gold")) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
                }
            }
        }
    }
}

@Composable
private fun asPlace(place: Place, content: @Composable () -> Unit) =
    com.daffyderp.rhylotic.feature.notes.PlaceLayout(
        place, onPlace = {},
        primary = com.daffyderp.rhylotic.feature.notes.newNoteDockPrimary(onNew = {}, onVoice = {}, onPhoto = {}, onTemplate = {}, onCapture = {}),
        content = content,
    )
