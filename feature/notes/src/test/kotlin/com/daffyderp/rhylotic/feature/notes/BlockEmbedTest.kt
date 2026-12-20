package com.daffyderp.rhylotic.feature.notes

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class BlockEmbedTest {
    @Test fun embedsOfABlockShowJustThatBlock() {
        val body = "# Notes\n\nIntro.\n\nThe ferry did not run. ^ferry1\n\nAfter."
        assertEquals("The ferry did not run.", sectionOf(body, "^ferry1"))
        assertEquals("Intro.\n\nThe ferry did not run. ^ferry1\n\nAfter.", sectionOf(body, "Notes"))
    }

    @Test fun linksKeepTheirAnchorAndReadCleanly() {
        var followed = ""
        val t = inline("See [[The storm#^ferry1]] and [[Ada#Early life]].", Color.Red, Color.Gray, { followed += "$it;" }, {})
        assertEquals("See The storm and Ada › Early life.", t.text)
        t.getLinkAnnotations(0, t.length).forEach { (it.item as androidx.compose.ui.text.LinkAnnotation.Clickable).linkInteractionListener?.onClick(it.item) }
        assertEquals("The storm#^ferry1;Ada#Early life;", followed)
    }
}
