package com.daffyderp.rhylotic

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.NoteVersion
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.daffyderp.rhylotic.feature.notes.EditorViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Putting back one paragraph, or the whole version, is one undo step: through the editor screen,
 * the real view model and the live editor, with typing just before it that must survive the undo.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class VersionRestoreUndoUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var db: RhyloticDatabase
    private lateinit var repo: NotesRepository
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val then = "The first paragraph.\n\nThe second, which goes.\n\nThe third stays."
    private val now = "The first paragraph, edited.\n\nThe third stays."
    private val version = NoteVersion(7, "n", "An older title", then, savedAt = 1_766_000_000_000)

    @Before fun setUp() {
        db = RhyloticDatabase.inMemory(ApplicationProvider.getApplicationContext()) { it.run() }
        repo = NotesRepository(db)
    }

    @After fun tearDown() { appScope.cancel(); db.close() }

    private fun openEditor(): EditorViewModel {
        val id = runBlocking { repo.createNote(title = "Chapter", body = now) }
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope)
        compose.waitUntil(5_000) { vm.state.value.note != null }
        compose.runOnUiThread { vm.setFormatted(false) } // writing, where Undo walks the live editor's history
        compose.setContent {
            val state by vm.state.collectAsState()
            RhyloticTheme {
                EditorContent(
                    state, emptyList(), listOf(version),
                    EditorActions(onTitle = vm::setTitle, onBody = vm::setBody, onFormatted = vm::setFormatted, onRestoreVersion = vm::restoreVersion),
                )
            }
        }
        compose.waitForNoteText(now)
        return vm
    }

    private fun typeThenOpenTheVersion(): String {
        // Typed just before (inside the undo history's merge window): Undo must leave it alone.
        compose.runOnUiThread { compose.liveEditor().setSelection(now.length) }
        compose.typeInNote(" More.")
        val typed = "$now More."
        assertEquals(typed, compose.noteText())
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Version history").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.onNodeWithTag("version-7").performSemanticsAction(SemanticsActions.OnClick)
        return typed
    }

    @Test fun oneParagraphBackIsOneUndoStep() {
        val vm = openEditor()
        val typed = typeThenOpenTheVersion()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Put it back")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Put it back").performSemanticsAction(SemanticsActions.OnClick)
        val restored = "The first paragraph, edited.\n\nThe second, which goes.\n\nThe third stays. More."
        compose.waitForNoteText(restored)
        compose.waitUntil(5_000) { vm.state.value.body == restored }
        // One Undo, the editor's own button.
        compose.onNodeWithContentDescription("Undo").performClick()
        compose.waitForNoteText(typed)
        compose.waitUntil(5_000) { vm.state.value.body == typed }
    }

    /** From Read (which has no Undo) the note opens for writing and the version comes back there, as one step Undo takes out. */
    @Test fun aVersionPutBackFromReadCanBeUndone() {
        val id = runBlocking { repo.createNote(title = "Chapter", body = now) }
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope)
        compose.waitUntil(5_000) { vm.state.value.note != null }
        assertEquals("a note with text opens in Read", true, vm.state.value.formatted)
        compose.setContent {
            val state by vm.state.collectAsState()
            RhyloticTheme { EditorContent(state, emptyList(), listOf(version), EditorActions(onTitle = vm::setTitle, onBody = vm::setBody, onFormatted = vm::setFormatted, onRestoreVersion = vm::restoreVersion)) }
        }
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Version history").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.onNodeWithTag("version-7").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Restore the whole version")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Restore the whole version").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForNoteText(then)
        assertEquals(false, vm.state.value.formatted)
        compose.waitUntil(5_000) { vm.state.value.body == then }
        compose.onNodeWithContentDescription("Undo").performClick()
        compose.waitForNoteText(now)
        compose.waitUntil(5_000) { vm.state.value.body == now }
    }

    @Test fun theWholeVersionBackIsOneUndoStep() {
        val vm = openEditor()
        val typed = typeThenOpenTheVersion()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Restore the whole version")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Restore the whole version").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForNoteText(then)
        assertEquals("the title stays as it is now", "Chapter", vm.state.value.title)
        compose.onNodeWithContentDescription("Undo").performClick()
        compose.waitForNoteText(typed)
        compose.waitUntil(5_000) { vm.state.value.body == typed }
        assertEquals("Chapter", vm.state.value.title)
    }
}
