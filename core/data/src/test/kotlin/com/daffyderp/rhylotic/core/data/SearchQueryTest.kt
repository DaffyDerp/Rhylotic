package com.daffyderp.rhylotic.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchQueryTest {
    @Test fun wordsBecomePrefixTerms() = assertEquals("gar* cat*", SearchQuery.toMatch("gar cat"))
    @Test fun phrasesStayPhrases() = assertEquals("\"old herbal\" ink*", SearchQuery.toMatch("\"old herbal\" ink"))
    @Test fun operatorsAndPunctuationAreDropped() = assertEquals("tea* cake*", SearchQuery.toMatch("tea OR -cake\""))
    @Test fun blankGivesNull() = assertNull(SearchQuery.toMatch("  ' - "))
}
