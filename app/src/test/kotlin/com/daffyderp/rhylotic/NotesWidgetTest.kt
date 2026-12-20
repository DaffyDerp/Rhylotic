package com.daffyderp.rhylotic

import android.content.Intent
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotesWidgetTest {
    private val app get() = ApplicationProvider.getApplicationContext<RhyloticApplication>()

    private fun factory() = Robolectric.buildService(NotesWidgetService::class.java).create().get().onGetViewFactory(Intent())

    @Test fun listsPinnedThenRecentAndHidesEverythingWhenLocked() = runBlocking {
        val notes = app.data.notes
        val old = notes.createNote(title = "Character notes", body = "Mara Quinn", now = 1_000)
        notes.createNote(title = "Shop hours", body = "Nine to five", now = 3_000)
        notes.createNote(title = "", body = "untitled thought", now = 2_000)
        notes.setPinned(old, true)
        val f = factory()
        f.onDataSetChanged()
        assertEquals(3, f.count)
        fun title(i: Int) = (f.getViewAt(i).apply(app, null) as android.view.ViewGroup).findViewById<TextView>(R.id.widget_item_title).text.toString()
        assertEquals(listOf("📌 Character notes", "Shop hours", "Untitled"), (0 until 3).map(::title))

        // "Lock Rhylotic" on: no titles on the home screen.
        app.data.locks.setUp("pw".toCharArray())
        app.data.settings.setAppLock(true)
        f.onDataSetChanged()
        assertEquals(0, f.count)
        app.data.settings.setAppLock(false)
    }
}
