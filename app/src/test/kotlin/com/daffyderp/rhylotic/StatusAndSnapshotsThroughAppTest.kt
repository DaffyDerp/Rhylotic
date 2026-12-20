package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.model.NoteLooks
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Status labels and named snapshots through the real app: More → Status… (a built-in label, then
 * one of the writer's own) is kept in the front matter and shows on the card; the list's More →
 * Filter by status… finds just those notes. More → Keep a snapshot… keeps the note as it is under a
 * name; Version history shows it by name, and an automatic version can be named from its compare.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class StatusAndSnapshotsThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }

    private fun choose(desc: String) {
        app.settle("the choice $desc") { app.hasMerged(hasContentDescription(desc) and hasClickAction()) }
        val n = compose.onAllNodes(hasContentDescription(desc) and hasClickAction())[0]
        runCatching { n.performScrollTo() }
        n.performSemanticsAction(SemanticsActions.OnClick)
        app.idle(100)
    }

    private fun chooseText(t: String) {
        app.settle("the chip $t") { app.hasMerged(hasText(t) and hasClickAction()) }
        compose.onAllNodes(hasText(t) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(100)
    }

    private fun openNote(title: String) {
        app.settle("the card $title") { app.hasMerged(hasText(title, substring = true) and hasClickAction()) }
        app.tap(hasText(title, substring = true) and hasClickAction())
        app.settle("the note") { app.has(hasContentDescription("More options")) }
    }

    @Test fun aStatusShowsOnTheCardAndFiltersTheList() {
        foldHome(compose.activity) // the list's own cards, not the home's
        val (id, other) = runBlocking {
            app.data.settings.setOnboarded(true)
            app.data.notes.createNote(title = "Chapter one", body = "The quay at dawn.") to app.data.notes.createNote(title = "Shopping", body = "Rope and tar.")
        }
        openNote("Chapter one")
        app.menu("Status…")
        app.settle("the status slip") { app.has(hasTestTag("status-slip")) }
        chooseText("Draft")
        app.settle("saved as Draft") { runBlocking { NoteLooks.read(app.data.notes.getNote(id)!!.body).status == "Draft" } }
        // A label of the writer's own, typed into the slip.
        app.menu("Status…")
        app.settle("the status slip again") { app.has(hasTestTag("status-custom")) }
        compose.onAllNodes(hasTestTag("status-custom") and hasSetTextAction())[0].performTextReplacement("Waiting on Sam")
        app.idle(100)
        app.tap(hasTestTag("status-use"))
        app.settle("saved as the writer's own") { runBlocking { NoteLooks.read(app.data.notes.getNote(id)!!.body).status == "Waiting on Sam" } }
        assertTrue("the text is untouched", runBlocking { app.data.notes.getNote(id)!!.body.endsWith("The quay at dawn.") })
        app.back()
        app.settle("the card's status") { app.shows("WAITING ON SAM") }
        // Filter by status: just that note.
        app.tapDesc("More")
        app.settle("the list's menu") { app.has(hasText("Filter by status…")) }
        compose.onAllNodes(hasText("Filter by status…") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(300)
        app.settle("the status sheet") { app.has(hasTestTag("status-sheet")) }
        compose.onAllNodes(hasClickAction() and hasContentDescription("Status: Waiting on Sam", substring = true) and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("status-sheet")))[0].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(500)
        app.settle("only the note with that status") { app.hasMerged(hasText("Chapter one", substring = true) and hasClickAction()) && !app.hasMerged(hasText("Shopping", substring = true) and hasClickAction()) }
        app.settle("the search naming the status") { app.shows("status Waiting on Sam") }
        assertFalse(other == id)
    }

    @Test fun aNamedSnapshotIsKeptAndAVersionCanBeNamed() {
        foldHome(compose.activity) // the list's own cards, not the home's
        val id = runBlocking {
            app.data.settings.setOnboarded(true)
            val id = app.data.notes.createNote(title = "The crossing", body = "First words.", now = 1_000)
            // One automatic version from earlier writing.
            app.data.notes.saveEdit(app.data.notes.getNote(id)!!.copy(body = "Second words."), now = 1_000 + NotesRepository.VERSION_INTERVAL_MS)
            id
        }
        openNote("The crossing")
        app.menu("Keep a snapshot…")
        app.settle("the snapshot slip") { app.has(hasTestTag("snapshot-name")) }
        compose.onAllNodes(hasTestTag("snapshot-name") and hasSetTextAction())[0].performTextReplacement("before the big rewrite")
        app.idle(100)
        app.tap(hasTestTag("snapshot-save"))
        app.settle("the snapshot kept") { runBlocking { app.data.notes.versions(id).first().any { it.name == "before the big rewrite" && it.body == "Second words." } } }
        // Version history shows it by name; the automatic one is named from its compare view.
        app.menu("Version history")
        app.settle("the history") { app.shows("before the big rewrite") }
        assertTrue(app.shows("kept for good"))
        val auto = runBlocking { app.data.notes.versions(id).first().single { it.name == null } }
        compose.onAllNodes(hasTestTag("version-${auto.id}"))[0].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(300)
        app.settle("the compare view") { app.has(hasTestTag("version-name")) }
        compose.onAllNodes(hasTestTag("version-name"))[0].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(500)
        app.settle("the naming slip") { app.has(hasTestTag("snapshot-name")) }
        compose.onAllNodes(hasTestTag("snapshot-name") and hasSetTextAction())[0].performTextReplacement("the first draft")
        app.idle(100)
        app.tap(hasTestTag("snapshot-save"))
        app.settle("the version named") { runBlocking { app.data.notes.versions(id).first().any { it.id == auto.id && it.name == "the first draft" } } }
        assertEquals(2, runBlocking { app.data.notes.versions(id).first().count { it.name != null } })
    }
}
