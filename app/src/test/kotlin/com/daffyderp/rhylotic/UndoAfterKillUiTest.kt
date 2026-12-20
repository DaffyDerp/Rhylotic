package com.daffyderp.rhylotic

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.editor.LiveMarkdownEditor
import com.daffyderp.rhylotic.feature.notes.editor.UndoStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Swiping the app away from recents kills it after ON_STOP without disposing anything. The undo
 * history must already be on disk by then, saved against the same text as the note's body.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class UndoAfterKillUiTest {
    @get:Rule val compose = createComposeRule()

    private class Owner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    @Test fun historySavedOnStopRestoresUndoAfterAKill() {
        val store = UndoStore(ApplicationProvider.getApplicationContext())
        val owner = Owner().apply { registry.currentState = Lifecycle.State.RESUMED }
        var value by mutableStateOf(TextFieldValue("Hello", TextRange(5)))
        var editor by mutableStateOf(1)
        val killed = java.util.concurrent.atomic.AtomicBoolean(false) // read on the save thread
        val saved = CountDownLatch(1)
        var savedText: String? = null
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                RhyloticTheme {
                    key(editor) {
                        LiveMarkdownEditor(
                            value, { value = it }, historyKey = "kill-test",
                            loadHistory = store::load,
                            saveHistory = { k, h, t -> if (!killed.get()) { store.save(k, h, t); savedText = t; saved.countDown() } },
                        )
                    }
                }
            }
        }
        compose.typeInNote(" world")
        assertEquals("Hello world", compose.noteText())

        // Home or recents: ON_STOP. The screen saves the body now; the history goes with it.
        compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.CREATED }
        assertTrue("history saved on ON_STOP", saved.await(5, TimeUnit.SECONDS))
        assertEquals("saved against the body as it is", value.text, savedText)

        // The process dies: nothing else runs, not even the editor's dispose.
        killed.set(true)
        // Opened again: a new editor on the saved text finds its undo.
        compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.RESUMED; editor = 2 }
        val v = compose.liveEditor()
        compose.runOnUiThread { while (v.undo()) Unit }
        compose.waitForIdle()
        assertEquals("Hello", compose.noteText())
    }
}
