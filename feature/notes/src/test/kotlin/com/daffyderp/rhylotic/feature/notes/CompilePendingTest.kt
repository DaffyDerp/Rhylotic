package com.daffyderp.rhylotic.feature.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The compile waiting on the file picker is saved as a string, so it survives the activity being recreated. */
class CompilePendingTest {
    @Test fun theChoiceSurvivesItsRoundTrip() {
        for (f in CompileFormat.entries) {
            val o = CompileOptions(sceneTitles = true, sceneBreak = "* | *", titlePage = false)
            assertEquals(f to o, decodePending(encodePending(f, o)))
        }
        assertEquals(CompileFormat.Epub to CompileOptions(), decodePending(encodePending(CompileFormat.Epub, CompileOptions())))
        assertNull(decodePending("nonsense"))
        assertNull(decodePending("Mobi|true|true|#"))
    }
}
