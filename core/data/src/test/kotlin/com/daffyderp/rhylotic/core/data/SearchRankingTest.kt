package com.daffyderp.rhylotic.core.data

import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRankingTest {
    /** matchinfo('pcnalx') for 1 phrase, 2 columns (title, body). */
    private fun info(titleHits: Int, bodyHits: Int, titleLen: Int = 3, bodyLen: Int = 100) =
        intArrayOf(1, 2, 1000, 3, 100, titleLen, bodyLen, titleHits, titleHits * 10, 50, bodyHits, bodyHits * 10, 300)

    @Test fun titleHitOutweighsBodyHit() {
        assertTrue(SearchRanking.bm25(info(1, 0)) > SearchRanking.bm25(info(0, 1)))
    }

    @Test fun moreHitsScoreHigherButSaturate() {
        val one = SearchRanking.bm25(info(0, 1)); val five = SearchRanking.bm25(info(0, 5)); val fifty = SearchRanking.bm25(info(0, 50))
        assertTrue(five > one)
        assertTrue("saturates", fifty - five < five - one)
    }

    @Test fun malformedBlobScoresZero() {
        assertTrue(SearchRanking.bm25(intArrayOf(1)) == 0.0)
    }
}
