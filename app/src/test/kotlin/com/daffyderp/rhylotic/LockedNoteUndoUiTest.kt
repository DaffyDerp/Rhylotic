package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlinx.coroutines.launch

/**
 * Locking a note while its editor is open: the editor saves its undo history when it lets go of
 * the note, on a background thread, and that save used to be able to land after the lock deleted
 * the file, leaving the note's words in the clear on disk. The lock now refuses the note's saves
 * before the editor lets go.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class LockedNoteUndoUiTest {
    @get:Rule val compose = createComposeRule()

    private val undoDir get() = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "undo")

    @Test fun lockingWhileWritingLeavesNoUndoFile() {
        undoDir.deleteRecursively()
        val start = SampleData.editorFormatted.copy(title = "Diary", body = "The ring", formatted = false, isLocked = false)
        var state by mutableStateOf(start)
        compose.setContent {
            RhyloticTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    EditorContent(state, emptyList(), emptyList(), EditorActions(onBody = { b -> state = state.copy(body = b) }))
                }
            }
        }
        compose.typeInNote(" is sapphire")
        compose.waitForIdle()
        // Hold the history queue, so the editor's save on letting go lands after everything the lock
        // does on the main thread (the worst order, which a slow disk can give).
        val gate = java.util.concurrent.CountDownLatch(1)
        com.daffyderp.rhylotic.feature.notes.editor.HistoryWrites.scope.launch { gate.await() }
        // Lock it: the editor lets go of the note (its history key goes) and the screen shows it locked.
        compose.runOnIdle { state = state.copy(isLocked = true, body = "") }
        compose.waitForIdle()
        repeat(5) { Thread.sleep(40); compose.waitForIdle() }
        gate.countDown()
        // Let the queued history writes finish.
        val done = java.util.concurrent.CountDownLatch(1)
        com.daffyderp.rhylotic.feature.notes.editor.HistoryWrites.scope.launch { done.countDown() }
        assertTrue(done.await(5, java.util.concurrent.TimeUnit.SECONDS))
        val left = undoDir.listFiles().orEmpty().filter { it.readText().contains("sapphire") }
        assertTrue("undo files holding the locked note's words: ${left.map { it.name }}", left.isEmpty())
    }
}
