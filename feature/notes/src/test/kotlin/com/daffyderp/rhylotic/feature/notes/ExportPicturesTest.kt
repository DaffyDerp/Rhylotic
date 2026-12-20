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
}
