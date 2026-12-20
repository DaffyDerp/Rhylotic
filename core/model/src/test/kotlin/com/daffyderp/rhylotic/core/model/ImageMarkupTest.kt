package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageMarkupTest {
    @Test fun captionAndWidth() {
        assertEquals(ImageMarkup.Image("The north bed in March", 60, "att:fern"), ImageMarkup.parseLine("![The north bed in March|60](att:fern)"))
        assertEquals(ImageMarkup.Image("Fern", null, "att:fern"), ImageMarkup.parseLine("  ![Fern](att:fern)  "))
        assertEquals(ImageMarkup.Image("", 40, "att:x"), ImageMarkup.parseLine("![|40%](att:x)"))
        // Out-of-range or full sizes are not widths.
        assertEquals("a|5" to null, ImageMarkup.splitAlt("a|5"))
        assertEquals("a" to null, ImageMarkup.splitAlt("a|100"))
        assertNull(ImageMarkup.parseLine("Text ![x](att:y) inline"))
    }

    @Test fun resizingKeepsTheCaption() {
        assertEquals("![Fern|50](att:fern)", ImageMarkup.withWidth("![Fern](att:fern)", 50))
        assertEquals("![Fern](att:fern)", ImageMarkup.withWidth("![Fern|50](att:fern)", null))
        assertEquals("  ![Fern|33](att:fern)", ImageMarkup.withWidth("  ![Fern|75](att:fern)", 33))
        assertNull(ImageMarkup.withWidth("not an image", 50))
    }
}
