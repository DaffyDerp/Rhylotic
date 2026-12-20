package com.daffyderp.rhylotic

import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * The toolbar's Undo and Redo walk the writing view's own history, exactly as Ctrl+Z does: off
 * when there is nothing to take back, and never bringing back text once the history is spent
 * (the view model's own undo used to, after a save's pause, and then flipped back and forth).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class UndoToolbarUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var db: RhyloticDatabase
    private lateinit var repo: NotesRepository
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val kept = "Kept text."

    @Before fun setUp() {
        db = RhyloticDatabase.inMemory(ApplicationProvider.getApplicationContext()) { it.run() }
        repo = NotesRepository(db)
    }

    @After fun tearDown() { appScope.cancel(); db.close() }

    private fun openEditor(): EditorViewModel {
        val id = runBlocking { repo.createNote(title = "Chapter", body = kept) }
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope)
        compose.waitUntil(5_000) { vm.state.value.note != null }
        compose.runOnUiThread { vm.setFormatted(false) }
        compose.setContent {
            val state by vm.state.collectAsState()
            RhyloticTheme { EditorContent(state, emptyList(), emptyList(), EditorActions(onTitle = vm::setTitle, onBody = vm::setBody, onFormatted = vm::setFormatted)) }
        }
        compose.waitForNoteText(kept)
        compose.runOnUiThread { compose.liveEditor().setSelection(kept.length) }
        compose.waitForIdle()
        return vm
    }

    private fun undo() = compose.onNodeWithContentDescription("Undo")
    private fun redo() = compose.onNodeWithContentDescription("Redo")
    private fun undoEnabled() = compose.onNodeWithContentDescription("Undo").fetchSemanticsNode().config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled).not()

    /** Lets the save's pause pass (600 ms after typing). */
    private fun pause(vm: EditorViewModel) {
        compose.runOnUiThread { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2)) }
        compose.waitUntil(5_000) { vm.state.value.saved }
    }

    private fun ctrl(key: Int, shift: Boolean = false): Boolean {
        var done = false
        compose.runOnUiThread {
            val meta = KeyEvent.META_CTRL_ON or (if (shift) KeyEvent.META_SHIFT_ON else 0)
            done = compose.liveEditor().onKeyShortcut(key, KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, key, 0, meta))
        }
        compose.waitForIdle()
        return done
    }

    @Test fun undoStopsAtTheStartAndNeverBringsTextBack() {
        val vm = openEditor()
        undo().assertIsNotEnabled()
        redo().assertIsNotEnabled()
        compose.typeInNote(" More.")
        undo().assertIsEnabled()
        pause(vm)
        var presses = 0
        while (undoEnabled() && presses < 8) { undo().performClick(); compose.waitForIdle(); presses++ }
        assertEquals("two steps: the space, then the word", 2, presses)
        assertEquals(kept, compose.noteText())
        undo().assertIsNotEnabled()
        redo().assertIsEnabled()
        // Pressed again anyway (and after another pause): nothing comes back.
        undo().performClick()
        pause(vm)
        undo().performClick()
        compose.waitForIdle()
        assertEquals(kept, compose.noteText())
        assertEquals(kept, vm.state.value.body)
    }

    @Test fun theToolbarAndCtrlZAgree() {
        openEditor()
        compose.typeInNote(" More.")
        assertTrue(ctrl(KeyEvent.KEYCODE_Z))
        assertEquals("$kept ", compose.noteText())
        undo().assertIsEnabled()
        undo().performClick()
        compose.waitForIdle()
        assertEquals(kept, compose.noteText())
        undo().assertIsNotEnabled()
        assertFalse("Ctrl+Z has nothing left either", ctrl(KeyEvent.KEYCODE_Z))
        assertEquals(kept, compose.noteText())
        redo().performClick()
        compose.waitForIdle()
        assertEquals("$kept ", compose.noteText())
        assertTrue(ctrl(KeyEvent.KEYCODE_Z, shift = true))
        assertEquals("$kept More.", compose.noteText())
        redo().assertIsNotEnabled()
        assertFalse(ctrl(KeyEvent.KEYCODE_Y))
    }
}
