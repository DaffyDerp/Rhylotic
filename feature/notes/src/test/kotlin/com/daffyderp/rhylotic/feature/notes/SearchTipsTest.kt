package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.data.SearchOperators
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTipsTest {
    @Test fun everyTipIsARealSearchThatFitsItsColumn() {
        for ((example, meaning) in SEARCH_TIPS) {
            assertTrue("$example fits the 16-character column", example.length <= 16)
            assertTrue("$example has a meaning", meaning.isNotBlank())
            assertFalse("$example searches for something", SearchOperators.parse(example).isEmpty)
        }
        // The operator tips really are read as operators, not searched as words.
        for (op in listOf("#novel", "in:Letters", "title:chapter", "has:task", "no:tags", "is:pinned", "after:2026-12-01")) {
            assertTrue("$op is an operator", SearchOperators.parse(op).hasFilters)
        }
        assertTrue("ferry -storm leaves storm out", SearchOperators.parse("ferry -storm").exclude == listOf("storm"))
    }
}
