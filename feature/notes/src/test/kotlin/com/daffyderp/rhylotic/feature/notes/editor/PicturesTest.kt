package com.daffyderp.rhylotic.feature.notes.editor

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Pictures in the live editor: decoded no larger than the page, off the main thread, a stand-in of
 * the right shape until then, and never decoded again when their line is restyled.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PicturesTest {
    private fun theme(brightness: Float = 1f) = LiveTheme(
        ink = 0xFF111111.toInt(), inkSoft = 0xFF555555.toInt(), inkFaint = 0xFF999999.toInt(), accent = 0xFF7B2C30.toInt(), onAccent = -1,
        accentWash = 0x337B2C30, highlight = 0x55FFDD00, codeWell = 0xFFEDE6D8.toInt(), match = 0x55FFDD00, matchCurrent = 0x99FFDD00.toInt(),
        calloutNote = 0x22000000, calloutWarning = 0x22FF0000, calloutTip = 0x2200FF00,
        textSize = 40f, lineHeight = 1.6f,
        face = { _, _, _ -> Typeface.SERIF },
        imageBrightness = brightness,
    )

    /** A phone photo's size: 4032 × 3024. */
    private val photo: java.io.File by lazy {
        val f = java.io.File.createTempFile("photo", ".jpg")
        val bmp = Bitmap.createBitmap(4032, 3024, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF7799AA.toInt()) }
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 60, it) }
        bmp.recycle()
        f
    }

    @Before fun setUp() { Pictures.clear(); Pictures.decodes.set(0) }

    @Test fun aPhotoDecodesToThePageWidth() {
        val bmp = Pictures.decode(photo, 1080)!!
        assertEquals("no wider than the page", 1080, bmp.width)
        assertEquals(810, bmp.height)
        assertTrue("about 3.5 MB, not 12", bmp.byteCount <= 1080 * 810 * 4)
        val small = Pictures.decode(photo, 5000)!!
        assertEquals("never enlarged", 4032, small.width)
    }

    private fun spanOf(v: LiveEditText): Any = v.editableText.let { e -> e.getSpans(0, e.length, ImageBlockSpan::class.java).single() }
    private fun bitmapOf(span: Any): Bitmap? = ImageBlockSpan::class.java.getDeclaredField("bitmap").apply { isAccessible = true }.get(span) as Bitmap?
    private fun heightOf(span: Any): Int {
        val fm = Paint.FontMetricsInt()
        (span as android.text.style.ReplacementSpan).getSize(Paint(), "x", 0, 1, fm)
        return -fm.ascent
    }

    /** Waits for the decoding thread, then runs what it posted back. */
    private fun settle() {
        val done = CountDownLatch(1)
        Pictures.background.execute { done.countDown() }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun aStandInFirstThenThePictureOnceAndNeverAgain() {
        // Hold the decoding thread, so what the first frame shows is what styling alone gives.
        val hold = CountDownLatch(1)
        Pictures.background.execute { hold.await(10, TimeUnit.SECONDS) }
        val v = LiveEditText(ApplicationProvider.getApplicationContext())
        v.theme = theme()
        v.isFocusedForStyling = true
        v.imageFile = { t -> if (t == "att:photo") photo else null }
        val body = "Before.\n\n![The quay](att:photo)\n\nAfter."
        v.setMarkdown(body, selStart = 0)
        val first = spanOf(v)
        val stand = bitmapOf(first)
        assertNotNull("a stand-in holds the picture's place", stand)
        assertEquals("nothing was decoded on the main thread", 0, Pictures.decodes.get())
        assertEquals("the stand-in has the photo's proportions", 4f / 3f, stand!!.width.toFloat() / stand.height, 0.01f)
        val placeholderHeight = heightOf(first)
        hold.countDown()
        settle()
        val span = spanOf(v)
        val pic = bitmapOf(span)!!
        assertNotSame(stand, pic)
        assertEquals(1, Pictures.decodes.get())
        val page = v.resources.displayMetrics.widthPixels - v.totalPaddingLeft - v.totalPaddingRight
        assertTrue("decoded at ${pic.width}, the page is $page", pic.width <= page)
        assertEquals("the line was as tall before the picture came as after", heightOf(span).toFloat(), placeholderHeight.toFloat(), 3f)
        // The cursor visits the line and leaves; Enter beside it; a new theme: the line is restyled each time.
        v.setSelection(body.indexOf("![") + 2)
        v.setSelection(0)
        v.editableText.insert(body.length, "\n")
        v.theme = theme()
        settle()
        assertSame("the same picture, from the cache", pic, bitmapOf(spanOf(v)))
        assertEquals("and never decoded again", 1, Pictures.decodes.get())
    }

    @Test fun lamplightStillDimsThePicture() {
        val v = LiveEditText(ApplicationProvider.getApplicationContext())
        v.theme = theme(brightness = 0.82f)
        v.imageFile = { photo }
        v.setMarkdown("![](att:photo)\n\nAfter.", selStart = 20)
        settle()
        val span = spanOf(v)
        assertNotNull(bitmapOf(span))
        val paint = ImageBlockSpan::class.java.getDeclaredField("bitmapPaint").apply { isAccessible = true }.get(span) as Paint
        assertNotNull("drawn through the dimming filter", paint.colorFilter)
    }
}
