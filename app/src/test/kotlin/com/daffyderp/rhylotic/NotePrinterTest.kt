package com.daffyderp.rhylotic

import androidx.activity.ComponentActivity
import com.daffyderp.rhylotic.feature.notes.NotePrinter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowWebView

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotePrinterTest {
    @Test fun printingLaysOutTheNoteOffline() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val view = NotePrinter.print(activity, "Character notes", "- [ ] Mara Quinn\n![sketch](att:none)", null)
        val loaded: ShadowWebView.LoadDataWithBaseURL = org.robolectric.Shadows.shadowOf(view).lastLoadDataWithBaseURL
        assertNull("no base URL: nothing relative can reach the network", loaded.baseUrl)
        assertEquals("text/html", loaded.mimeType)
        assertTrue(loaded.data.contains("<h1 class=\"title\">Character notes</h1>"))
        assertTrue(loaded.data.contains("☐</span> Mara Quinn"))
    }
}
