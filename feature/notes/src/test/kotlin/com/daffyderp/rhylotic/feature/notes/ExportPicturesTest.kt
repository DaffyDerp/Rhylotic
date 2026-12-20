package com.daffyderp.rhylotic.feature.notes

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** How a note's picture is read for EPUB and Word (real decoding: native graphics). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExportPicturesTest {
    @get:Rule val dir = TemporaryFolder()

    private fun file(name: String, w: Int, h: Int, format: Bitmap.CompressFormat, alpha: Boolean = false): java.io.File {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(if (alpha) 0x802F4A3A.toInt() else 0xFF2F4A3A.toInt())
        return dir.newFile(name).apply { outputStream().use { bmp.compress(format, 90, it) } }
    }

    @Test fun aPngOfSensibleSizeGoesInAsItIs() {
        val f = file("wall.png", 400, 300, Bitmap.CompressFormat.PNG)
        val img = exportImage(f)!!
        assertEquals("image/png", img.mime)
        assertEquals(400 to 300, img.width to img.height)
        assertTrue("the file's own bytes", img.bytes.contentEquals(f.readBytes()))
    }

    @Test fun aWebpIsWrittenAgainAsJpegAndATransparentOneAsPng() {
        val photo = exportImage(file("gull.webp", 300, 200, Bitmap.CompressFormat.WEBP))!!
        assertEquals("image/jpeg", photo.mime)
        assertEquals(300 to 200, photo.width to photo.height)
        val glass = exportImage(file("glass.webp", 120, 80, Bitmap.CompressFormat.WEBP, alpha = true))!!
        assertEquals("transparency kept", "image/png", glass.mime)
    }

    @Test fun aHugePictureIsScaledToTheExportSize() {
        val img = exportImage(file("panorama.png", 4000, 1000, Bitmap.CompressFormat.PNG))!!
        assertEquals(EXPORT_MAX_PX, img.width)
        assertEquals(EXPORT_MAX_PX / 4, img.height)
    }

    @Test fun whatCantBeReadIsNull() {
        assertNull(exportImage(null))
        assertNull(exportImage(java.io.File(dir.root, "gone.png")))
        assertNull(exportImage(dir.newFile("note.txt").apply { writeText("not a picture") }))
    }

    /** The PDF's pictures: scaled as EPUB and Word scale them, not the full photo inlined. */
    @Test fun thePdfSetsAHugePictureAtTheExportSize() {
        val big = file("harbour.png", 3000, 750, Bitmap.CompressFormat.PNG)
        val glass = file("glass.webp", 120, 80, Bitmap.CompressFormat.WEBP, alpha = true)
        val m = Manuscript("The Crossing", "", listOf(ManuscriptChapter("One", listOf(ManuscriptScene("Quay", "The quay.\n\n![The harbour|60](att:big)\n\n![Glass](att:glass)\n\n![Gone](att:gone)")))))
        val html = printableBook(m, CompileOptions(), "en") { id -> when (id) { "big" -> big; "glass" -> glass; else -> null } }
        val uris = Regex("<img src=\"data:([a-z/]+);base64,([A-Za-z0-9+/=]+)\"").findAll(html).map { it.groupValues[1] to java.util.Base64.getDecoder().decode(it.groupValues[2]) }.toList()
        assertEquals(2, uris.size)
        val (mime, bytes) = uris[0]
        val img = ExportImage.sniff(bytes)!!
        assertEquals("the data URI names the picture's own type", img.mime, mime)
        assertEquals("scaled to the export size, not 3000 px across", EXPORT_MAX_PX to EXPORT_MAX_PX / 4, img.width to img.height)
        assertEquals("a transparent picture stays a PNG (not a JPEG on black)", "image/png", uris[1].first)
        assertTrue("a picture that can't be read leaves its caption", html.contains("<p class=\"missing\">[Gone]</p>"))
        assertTrue("the caption and size are kept", html.contains("alt=\"The harbour\" style=\"width:60%\""))
    }
}
