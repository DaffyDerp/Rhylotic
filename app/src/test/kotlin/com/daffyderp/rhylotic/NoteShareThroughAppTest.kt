package com.daffyderp.rhylotic

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.daffyderp.rhylotic.core.designsystem.palette
import com.daffyderp.rhylotic.core.model.ThemeChoice
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * FEATURES.md, Editor → More → Share…: the note as plain text, a Markdown file, a PDF and a
 * picture, each handed to Android's share sheet (files through the FileProvider). Through the real
 * app: the note's menu, the sheet, the chooser intent, and the file it carries.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class NoteShareThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = AppDriver(compose)

    @org.junit.Before fun roots() = forgetFileProviderRoots()

    private val png: ByteArray by lazy {
        java.util.zip.ZipFile("../tools/e2e/fixtures/obsidian-vault.zip").use { z -> z.getInputStream(z.getEntry("Garden vault/attachments/ferry sign.png")).readBytes() }
    }

    private fun openAndShare(format: String): Intent {
        app.tapDesc("More options")
        app.choose("Share…")
        app.settle("the share sheet") { app.shows("Share the note") && app.shows("Markdown file") }
        app.choose(format)
        app.settle("the share sheet handed over") { !app.shows("Share the note") }
        var started: Intent? = null
        app.settle("the chooser") { (shadowOf(compose.activity).nextStartedActivity)?.also { started = it } != null }
        assertEquals(Intent.ACTION_CHOOSER, started!!.action)
        return started!!.getParcelableExtra(Intent.EXTRA_INTENT)!!
    }

    private fun streamFile(send: Intent): java.io.File {
        val uri = send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!
        assertEquals("content", uri.scheme)
        assertTrue("FLAG_GRANT_READ_URI_PERMISSION", send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        // The FileProvider serves it: exports/… under the cache.
        return java.io.File(compose.activity.cacheDir, uri.path!!.substringAfter("/exports/").let { "exports/$it" })
    }

    @Test fun shareAsTextMarkdownPdfAndPicture() {
        app.start {
            data.attachments.put("pic1", "ferry sign.png", "image/png", 1_766_000_000_000, png)
            data.notes.createNote(title = "Harbour", body = "The **ferry** left at six.\n\n- [ ] Buy tar\n- Rope\n\n![](att:pic1)\n\nSee [[Timetable|the table]].")
        }
        app.settle("the list") { app.shows("Harbour") }
        app.tapText("Harbour")
        app.settle("the note") { app.described("More options") }

        val text = openAndShare("Text")
        assertEquals("text/plain", text.type)
        assertEquals("Harbour\n\nThe ferry left at six.\n\n☐ Buy tar\n• Rope\n\nSee the table.\n", text.getStringExtra(Intent.EXTRA_TEXT))

        val md = openAndShare("Markdown file")
        assertEquals("text/markdown", md.type)
        val mdFile = streamFile(md)
        assertEquals("Harbour.md", mdFile.name)
        assertEquals("The **ferry** left at six.\n\n- [ ] Buy tar\n- Rope\n\n![](ferry%20sign.png)\n\nSee [[Timetable|the table]].", mdFile.readText())

        val pdf = openAndShare("PDF")
        assertEquals("application/pdf", pdf.type)
        val pdfBytes = streamFile(pdf).readBytes()
        assertTrue("a PDF", pdfBytes.decodeToString(0, 5) == "%PDF-")
        assertTrue("with a page", pdfBytes.decodeToString(0, minOf(pdfBytes.size, 4000)).let { it.contains("/Type /Page") || it.contains("/Type/Page") } || pdfBytes.decodeToString().contains("/Type /Page"))

        val picture = openAndShare("Picture")
        assertEquals("image/png", picture.type)
        val bmp = BitmapFactory.decodeFile(streamFile(picture).path)
        if (System.getenv("SHARE_SHOTS") != null) streamFile(picture).copyTo(java.io.File(System.getenv("SHARE_SHOTS"), "share-picture.png"), overwrite = true)
        assertEquals(1080, bmp.width)
        assertTrue("as tall as a title, words and a picture: ${bmp.height}", bmp.height > 450)
        assertEquals("on the note's paper (Paper here)", ThemeChoice.LIGHT.palette(false).page.toArgb(), bmp.getPixel(4, 4))
    }

    /** A locked note, closed, offers no Share (its words aren't there to share). */
    @Test fun aClosedLockedNoteOffersNoShare() {
        app.start {
            val id = data.notes.createNote(title = "Diary", body = "Private.")
            data.locks.setUp("tide".toCharArray()); data.locks.freshRecoveryKey.value = null
            data.locks.lock(id, hideTitle = false)
            data.locks.close()
        }
        app.settle("the list") { app.shows("Diary") }
        app.tapText("Diary")
        app.settle("the gate") { app.shows("This note is locked", substring = true) }
        assertTrue("no menu, so no Share", !app.described("More options") && !app.shows("Share…"))
    }
}
