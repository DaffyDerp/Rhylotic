package com.daffyderp.rhylotic.feature.notes

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** A block reference reads "Note › words…": the linked paragraph's opening words. */
class BlockRefLabelTest {
    private val lookup = NoteLookup { t ->
        if (t == "The storm") EmbeddedNoteText("The storm", "By noon the light went flat.\n\nShe counted the eggs twice and wrote the number down. ^eggs1") else null
    }

    @Test fun aBlockLinkReadsAsTheNoteAndItsWords() = runBlocking {
        val md = "See [[The storm#^eggs1]] and [[The storm#^gone]], [[Elsewhere#^x1]], [[The storm#^eggs1|the eggs]]."
        assertEquals(mapOf("The storm#^eggs1" to "The storm › She counted the eggs twice…"), blockRefLabels(md, lookup))
    }

    @Test fun aShortParagraphNeedsNoEllipsis() {
        assertEquals("By noon, flat.", blockSnippet("By noon, flat."))
        assertEquals("One two three four five…", blockSnippet("One two three four five, six"))
    }
}
