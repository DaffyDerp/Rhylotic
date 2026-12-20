package com.daffyderp.rhylotic

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.daffyderp.rhylotic.core.model.FontChoice
import com.daffyderp.rhylotic.core.model.ThemeChoice
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * FEATURES.md, Settings (appearance, backups, import, locks, storage, activity), the Trash, and
 * locked notes, through the real app. Rows that ask in a dialog with a text field (passwords,
 * names) can't settle under Robolectric and are left to the device flows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class SettingsThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = AppDriver(compose)

    private fun toSettings() {
        app.tap(hasText("Settings") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Role))
        app.settle("Settings") { app.shows("APPEARANCE") }
    }

    /** Scrolls the settings page to [text] (it is one long column). */
    private fun reveal(text: String) {
        val scroller = compose.onAllNodes(androidx.compose.ui.test.hasScrollAction() and androidx.compose.ui.test.hasAnyDescendant(hasText("APPEARANCE")))
        // The scroll animates on Compose's clock, which the driver moves by hand: let it run for the scroll.
        compose.mainClock.autoAdvance = true
        try { scroller[0].performScrollToNode(hasText(text, substring = true)) } finally { compose.mainClock.autoAdvance = false }
        app.idle()
    }

    private fun lastStarted(): Intent? = shadowOf(compose.activity).nextStartedActivityForResult?.intent

    /** Each theme swatch and font specimen is chosen with a tap, and the app takes it at once. */
    @Test fun themesAndFonts() {
        app.start()
        toSettings()
        for (t in listOf(ThemeChoice.DARK, ThemeChoice.NIGHT, ThemeChoice.SYSTEM, ThemeChoice.LIGHT)) {
            app.tapText(t.label)
            app.settle("${t.label} chosen") { app.db { app.data.settings.settings.first().theme } == t }
        }
        for (f in listOf(FontChoice.SANS, FontChoice.MONO, FontChoice.SERIF)) {
            app.tapText(f.label)
            app.settle("${f.label} chosen") { app.db { app.data.settings.settings.first().font } == f }
        }
    }

    /** Back up now (no folder yet: asks where to save), Choose a folder, Back up every day (asks for the folder first), Restore…, Import notes…: each opens the system picker it needs. */
    @Test fun backupsAndImportAskTheRightPickers() {
        app.start { data.notes.createNote(title = "Moss", body = "On the north wall.") }
        toSettings()
        reveal("Back up now")
        app.tapText("Back up now")
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, lastStarted()?.action)
        app.tapText("Choose")
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, lastStarted()?.action)
        app.tapText("Back up every day")
        assertEquals("the daily backup asks for its folder first", Intent.ACTION_OPEN_DOCUMENT_TREE, lastStarted()?.action)
        app.tapText("Restore…")
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, lastStarted()?.action)
        reveal("Import notes…")
        app.tap(hasTestTag("import-libraries2"))
        assertTrue("import asks for a file", lastStarted()?.action in setOf(Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_GET_CONTENT))
    }

    /** Locks with a password set: Lock Rhylotic, Lock now; a locked note's gate opens with the password; Remove lock. */
    @Test fun locksAndALockedNote() {
        app.start {
            data.locks.setUp("tide".toCharArray())
            data.locks.freshRecoveryKey.value = null
            val id = data.notes.createNote(title = "Letters", body = "Dear M., the ferry is late again.")
            data.locks.lock(id, hideTitle = false)
        }
        val id = app.db { app.data.notes.activeNotes.first() }.single().id
        toSettings()
        reveal("Lock Rhylotic")
        app.tapText("Lock Rhylotic")
        app.settle("app lock on") { app.db { app.data.settings.settings.first().appLock } }
        app.tapText("Lock Rhylotic")
        app.settle("app lock off") { !app.db { app.data.settings.settings.first().appLock } }
        reveal("Lock now")
        app.tapText("Lock now")
        app.settle("locked") { !app.data.locks.isOpen && app.shows("Locked notes are locked.") }

        app.tap(hasText("Notes") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Role))
        app.settle("the list") { app.shows("Letters") }
        app.tapText("Letters")
        app.settle("the gate") { app.shows("Unlock") && !app.shows("the ferry is late", substring = true) }
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("tide")
        app.tapText("Unlock")
        app.settle("open") { app.shows("Dear M., the ferry is late again.", substring = true) }
        app.tapDesc("More options")
        app.choose("Remove lock")
        app.settle("unlocked for good") { app.db { app.data.notes.getNote(id)!!.lockPayload } == null }
    }

    /** Lock Rhylotic on: the app opens on its gate; a wrong password says so, the right one opens the notes. */
    @Test fun theAppLockGate() {
        app.db {
            app.data.settings.setOnboarded(true)
            app.data.locks.setUp("tide".toCharArray())
            app.data.locks.freshRecoveryKey.value = null
            app.data.settings.setAppLock(true)
            app.data.notes.createNote(title = "Moss", body = "On the north wall.")
        }
        app.data.locks.appLocked.value = true
        app.settle("the gate, no notes") { app.shows("Rhylotic is locked") && !app.shows("Moss") }
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("tied")
        app.tapText("Unlock")
        app.settle("refused") { app.shows("That isn't the lock password.") }
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("tide")
        app.tapText("Unlock")
        app.settle("the notes") { app.shows("Moss") && !app.shows("Rhylotic is locked") }
    }

    /** Storage: Find unused attachments, with locked notes closed it asks for the password (a real row now); then Delete them, after asking. */
    @Test fun storage() {
        app.start {
            data.attachments.put("used1", "harbour.jpg", "image/jpeg", 1, ByteArray(10))
            data.attachments.put("spare1", "old.jpg", "image/jpeg", 1, ByteArray(20))
            data.notes.createNote(title = "Harbour", body = "![](att:used1)")
            data.locks.setUp("tide".toCharArray())
            data.locks.freshRecoveryKey.value = null
            val sealed = data.notes.createNote(title = "Letters", body = "Dear M.")
            data.locks.lock(sealed, hideTitle = false)
            data.locks.close()
        }
        toSettings()
        reveal("Find unused attachments")
        app.tapText("Find unused attachments")
        app.settle("closed locked notes said, with a way to open them") { app.shows("Enter the lock password") && app.shows("Enter the lock password to check them too.", substring = true) }
        assertFalse("the old instruction named a control that doesn't exist", app.shows("Locks → enter the password", substring = true))

        // Opened (as the row's prompt does), the check finds the spare picture, and Delete them asks first.
        app.data.locks.open("tide".toCharArray())
        app.tapText("Find unused attachments")
        app.settle("one unused") { app.shows("1 attachment no note uses", substring = true) }
        app.choose("Delete them")
        app.choose("Delete")
        app.settle("deleted") { app.shows("Deleted 1 unused attachment.") }
        assertEquals(listOf("used1"), app.db { app.data.attachments.all() }.map { it.id })
    }

    /** Settings → Activity: what happened, a row opens its note, Clear asks first. */
    @Test fun activity() {
        app.start { data.notes.createNote(title = "Moss", body = "On the north wall.") }
        toSettings()
        reveal("What happened to your notes")
        app.tap(SemanticsMatcherOnLabel.startsWith("Open the activity list"))
        app.settle("the activity list") { app.shows("Activity") && app.shows("Moss", substring = true) }
        app.tap(SemanticsMatcherOnLabel.startsWith("Open Moss"))
        app.settle("the note opened") { app.described("More options") }
        app.back()
        app.settle("back on the activity list") { app.shows("Clear") }
        app.tapText("Clear")
        app.choose("Clear list")
        app.settle("cleared on screen, with Undo") { !app.shows("Moss", substring = true) && app.shows("Undo") }
        app.tapText("Undo")
        app.settle("Undo brings the list back") { app.shows("Moss", substring = true) }
        app.tapText("Clear")
        app.choose("Clear list")
        app.settle("cleared on screen") { !app.shows("Moss", substring = true) }
        app.idle(11_000)
        app.settle("cleared for good") { app.db { app.data.notes.activity.recent.first() }.isEmpty() }
    }

    /** The Trash: Restore (and Open from its snackbar), Delete after asking, Restore all, Empty trash after asking. */
    @Test fun theTrash() {
        app.start {
            for (t in listOf("Alpha", "Beta", "Gamma", "Delta")) data.notes.trash(data.notes.createNote(title = t, body = "x"))
        }
        app.tapDesc("More")
        app.choose("Trash")
        app.settle("the trash") { app.shows("Alpha") && app.shows("Delta") }
        fun inTrash() = app.db { app.data.notes.trashedNotes.first() }.map { it.title }.toSet()

        app.tap(hasText("Restore") and SemanticsMatcherOnLabel.any())
        app.settle("one restored, Open offered") { inTrash().size == 3 && app.shows("Open") }
        app.tapText("Open")
        app.settle("the restored note opened") { app.described("More options") }
        app.back()
        app.settle("back in the trash") { app.shows("Empty trash") }

        app.tap(hasText("Delete"))
        app.choose("Delete for good")
        // Gone from the list at once; deleted for good when its Undo has passed.
        app.settle("off the list, with Undo") { app.shows("Undo") && compose.onAllNodes(hasText("Restore") and SemanticsMatcherOnLabel.any()).fetchSemanticsNodes().size == 2 }
        assertEquals("still kept while Undo shows", 3, inTrash().size)
        app.idle(11_000)
        app.settle("one deleted") { inTrash().size == 2 }
        app.tapDesc("Trash options")
        app.choose("Restore all")
        app.settle("all restored") { inTrash().isEmpty() }

        app.db { app.data.notes.activeNotes.first().forEach { app.data.notes.trash(it.id) } }
        app.settle("trashed again") { app.shows("Empty trash") }
        app.tapText("Empty trash")
        app.choose("Delete for good")
        app.settle("emptied on screen, with Undo") { app.shows("Trash is empty") && app.shows("Undo") }
        app.tapText("Undo")
        app.settle("Undo brings them back") { app.shows("Empty trash") && inTrash().size == 3 }
        app.tapText("Empty trash")
        app.choose("Delete for good")
        app.settle("emptied on screen") { app.shows("Trash is empty") }
        app.idle(11_000)
        app.settle("empty") { inTrash().isEmpty() && app.db { app.data.notes.activeNotes.first() }.isEmpty() }
    }
}

internal fun SemanticsMatcherOnLabel.any() = androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.OnClick)
