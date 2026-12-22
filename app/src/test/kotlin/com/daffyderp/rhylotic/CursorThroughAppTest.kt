package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Where the cursor lands on opening search and an empty note: both faults the journeys met on an emulator. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class CursorThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = AppDriver(compose)

    /** On the emulator (journey 53) opening Search left the cursor nowhere: what was typed next was lost. */
    @Test fun openingSearchPutsTheCursorInIt() {
        app.start { data.notes.createNote(title = "Ferry times", body = "noon") }
        app.settle("the note") { app.shows("Ferry times") }
        app.tapDesc("Search notes")
        app.settle("the search field has the cursor") {
            compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction() and androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** On the emulator (journey 55) today's note opened with the cursor nowhere, and its first words were lost. */
    @Test fun todaysEmptyNoteOpensWithTheCursorInIt() {
        compose.mainClock.autoAdvance = false
        app.db { app.data.settings.setOnboarded(true); app.data.notes.createNote(title = "Ferry times", body = "noon") }
        app.settle("the home") { app.shows("Not started", substring = true) }
        app.tap(androidx.compose.ui.test.hasTestTag("home-daily"))
        app.settle("the page has the cursor") { runCatching { compose.liveEditor().hasFocus() }.getOrDefault(false) }
    }
}
