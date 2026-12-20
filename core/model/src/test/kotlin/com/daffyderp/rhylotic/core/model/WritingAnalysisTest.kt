package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WritingAnalysisTest {
    @Test fun sentencesWordsAndTheirPlaces() {
        val md = "The tide came in. Mr. Hale watched it rise! Did the boat hold?"
        val r = WritingAnalysis.analyse(md)
        assertEquals(3, r.sentences.size)
        assertEquals(listOf(4, 5, 4), r.sentences.map { it.words })
        assertEquals("The tide came in.", md.substring(r.sentences[0].start, r.sentences[0].end))
        assertEquals("Mr. Hale watched it rise!", md.substring(r.sentences[1].start, r.sentences[1].end))
        assertEquals(13, r.words)
    }

    @Test fun onlyProseCounts() {
        val md = """
            ---
            goal: 500
            ---
            # A heading that is not a sentence

            Read the [harbour notes](https://example.com/notes) and **the** [[Tides|tide table]] today. #boats

            ```
            val x = "code. is. not. prose."
            ```

            | Day | Time |
            |---|---|
            | Mon | 9 |

            ![a picture](att:p1)
        """.trimIndent()
        val r = WritingAnalysis.analyse(md)
        assertEquals(1, r.sentences.size)
        val s = r.sentences.single()
        assertEquals("Read the [harbour notes](https://example.com/notes) and **the** [[Tides|tide table]] today.", md.substring(s.start, s.end))
        // read, the, harbour, notes, and, the, tide, table, today
        assertEquals(9, s.words)
        assertTrue(r.frequent.none { it.word == "boats" || it.word == "example" || it.word == "https" || it.word == "goal" })
    }

    @Test fun eachListItemEndsItsSentence() {
        val md = "- buy rope\n- mend the sail\n- [ ] call the yard\n\n> A quote line\n> and another"
        val r = WritingAnalysis.analyse(md)
        assertEquals(listOf(2, 3, 3, 3, 2), r.sentences.map { it.words })
        assertEquals("mend the sail", md.substring(r.sentences[1].start, r.sentences[1].end))
    }

    @Test fun aParagraphWrappedOverLinesIsOneSentence() {
        val r = WritingAnalysis.analyse("The wind rose\nand the boats\nturned for home.")
        assertEquals(listOf(9), r.sentences.map { it.words })
    }

    @Test fun readingEaseAndGrade() {
        // Short words, short sentences: easy.
        val easy = WritingAnalysis.analyse("The cat sat on the mat. The dog ran to the sea. We all had fun.")
        assertTrue(easy.readingEase!! > 90)
        assertEquals("Very easy", WritingAnalysis.band(easy.readingEase!!))
        // Long words in one long sentence: difficult.
        val hard = WritingAnalysis.analyse("Notwithstanding considerable organisational complexity, institutional administrators systematically underestimated the comprehensive implications of interdisciplinary collaboration.")
        assertTrue(hard.readingEase!! < 30)
        assertTrue(hard.grade!! > 15)
        assertNull(WritingAnalysis.analyse("# Only a heading").readingEase)
    }

    @Test fun syllables() {
        val cases = mapOf("cat" to 1, "table" to 2, "make" to 1, "water" to 2, "beautiful" to 3, "wanted" to 2, "jumped" to 1, "boxes" to 2, "rides" to 1, "happy" to 2, "the" to 1, "see" to 1, "reading" to 2)
        for ((w, n) in cases) assertEquals(w, n, WritingAnalysis.syllablesIn(w))
    }

    @Test fun longSentencesAndTheLongest() {
        val long = (1..30).joinToString(" ") { "word$it" }.replace(Regex("\\d+"), "") + "."
        val md = "Short one. $long Another short."
        val r = WritingAnalysis.analyse(md)
        assertEquals(1, r.longSentences(25).size)
        assertEquals(30, r.longest!!.words)
        assertEquals(long, md.substring(r.longest!!.start, r.longest!!.end))
    }

    @Test fun frequentWordsLeaveCommonOnesOut() {
        val r = WritingAnalysis.analyse("The harbour was quiet. The harbour master said the harbour's boats were in. Boats, boats, boats.")
        assertEquals(WritingAnalysis.WordCount("boats", 4), r.frequent[0])
        assertEquals(WritingAnalysis.WordCount("harbour", 3), r.frequent[1])
        assertTrue(r.frequent.none { it.word in setOf("the", "was", "said", "were") })
        assertNotNull(r.frequent.firstOrNull { it.word == "master" })
    }

    @Test fun aNameKeepsItsCapitalAWordDoesnt() {
        val r = WritingAnalysis.analyse("Ada rowed. Ada waited. Harbour lights. The harbour slept.")
        assertEquals(WritingAnalysis.WordCount("Ada", 2), r.frequent[0])
        assertEquals(WritingAnalysis.WordCount("harbour", 2), r.frequent[1])
    }

    @Test fun quotesAfterTheFullStopStayInTheSentence() {
        val md = "“Come in,” she said. “The tea is ready.” He came."
        val r = WritingAnalysis.analyse(md)
        assertEquals(3, r.sentences.size)
        assertEquals("“The tea is ready.”", md.substring(r.sentences[1].start, r.sentences[1].end).trimStart())
    }
}
