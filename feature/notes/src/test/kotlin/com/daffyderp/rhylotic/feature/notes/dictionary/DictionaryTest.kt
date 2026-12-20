package com.daffyderp.rhylotic.feature.notes.dictionary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The real asset the app ships, read as the app reads it. */
class DictionaryTest {
    private val dict by lazy { Dictionary.from(File("src/main/assets/" + Dictionary.ASSET).readBytes()) }

    @Test fun theAssetFitsItsBudget() {
        val f = File("src/main/assets/" + Dictionary.ASSET)
        assertTrue("${f.length()} bytes", f.length() < 4_000_000)
        assertTrue("about 127,000 words", dict.size in 120_000..150_000)
    }

    @Test fun definitionsSynonymsAndAntonyms() {
        val e = dict.lookup("happy")!!
        assertEquals("happy", e.word)
        assertNull(e.asked)
        val adj = e.parts.first { it.pos == Dictionary.Pos.ADJECTIVE }
        val first = adj.senses.first()
        assertEquals("enjoying or showing or marked by joy or pleasure", first.definition)
        assertEquals("a happy smile", first.example)
        assertTrue("unhappy is happy's opposite", "unhappy" in first.antonyms)
        val all = adj.senses.flatMap { it.synonyms }
        assertTrue(all.toString(), "felicitous" in all && "glad" in all)
        assertTrue("never its own synonym", "happy" !in all)
    }

    @Test fun partsOfSpeechInOrderOfUse() {
        val run = dict.lookup("run")!!
        // "run" is a verb far more often than a noun.
        assertEquals(Dictionary.Pos.VERB, run.parts.first().pos)
        assertTrue(run.parts.any { it.pos == Dictionary.Pos.NOUN })
        assertTrue(run.parts.first().senses.size > 30)
    }

    @Test fun inflectedWordsFindTheirBase() {
        assertEquals("goose", dict.lookup("geese")!!.word)
        assertEquals("run", dict.lookup("ran")!!.word)
        val boats = dict.lookup("boats")!!
        assertEquals("boat", boats.word)
        assertEquals("boats", boats.asked)
        assertEquals("chat", dict.lookup("chatted")!!.word)
        assertEquals("grab", dict.lookup("grabbing")!!.word)
        // "running" is a word of its own, and a form of "run".
        val running = dict.lookup("Running")!!
        assertEquals("running", running.word)
        assertTrue(running.seeAlso.toString(), "run" in running.seeAlso)
    }

    @Test fun selectionsAreTidiedFirst() {
        assertEquals("harbour", Dictionary.normalise("  “Harbour’s,” "))
        assertNotNull(dict.lookup("“Melancholy.”"))
        assertEquals("ice cream", dict.lookup("ice-cream")!!.word)
        // Written as WordNet writes it where it is never in lower case.
        assertEquals("DNA", dict.lookup("dna")!!.word)
        assertEquals("earth", dict.lookup("Earth")!!.word)
    }

    @Test fun nothingFoundOffersNearbyWords() {
        assertNull(dict.lookup("blorptastic"))
        assertNull(dict.lookup("   "))
        val near = dict.nearby("harbur")
        assertTrue(near.toString(), near.any { it.startsWith("harb") })
    }

    @Test fun lookUpsAreQuick() {
        dict.lookup("set")
        val t = System.nanoTime()
        for (w in listOf("light", "take", "break", "line", "melancholy", "serendipity", "quiet", "walk")) assertNotNull(w, dict.lookup(w))
        val ms = (System.nanoTime() - t) / 1_000_000
        assertTrue("8 look-ups took $ms ms", ms < 2_000)
    }
}
