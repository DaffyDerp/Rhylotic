package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BlockRefsTest {
    private val body = "Intro paragraph.\n\nThe ferry did not run. ^ferry1\n\n- a list item ^item-2\n\nLast."

    @Test fun findsBlocksById() {
        assertEquals("The ferry did not run.", BlockRefs.block(body, "ferry1"))
        assertEquals("- a list item", BlockRefs.block(body, "item-2"))
        assertNull(BlockRefs.block(body, "nope"))
        assertEquals(setOf("ferry1", "item-2"), BlockRefs.ids(body))
    }

    @Test fun parsesReferences() {
        val r = BlockRefs.refs("See [[The storm#^ferry1]] and [[Ada#^abc|her line]].")
        assertEquals(listOf("The storm" to "ferry1", "Ada" to "abc"), r.map { it.title to it.id })
        assertEquals("her line", r[1].alias)
    }

    @Test fun ensureIdOnlyAppendsTheMarker() {
        val m = BlockRefs.ensureId(body, body.indexOf("Intro") + 2, kotlin.random.Random(7))!!
        assertEquals(body.replace("Intro paragraph.", "Intro paragraph. ^${m.id}"), m.body)
        assertEquals(6, m.id.length)
        // A block that has one keeps it, and the text doesn't change.
        val again = BlockRefs.ensureId(body, body.indexOf("ferry did"))!!
        assertEquals("ferry1", again.id)
        assertEquals(body, again.body)
        assertNull(BlockRefs.ensureId("one\n\n\n\ntwo", 4))
    }
}
