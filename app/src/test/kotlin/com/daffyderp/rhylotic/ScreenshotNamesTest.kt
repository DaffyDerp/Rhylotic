package com.daffyderp.rhylotic

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Each screenshot is saved under its name, so a name listed twice silently overwrites the first
 * picture (two tablet editor shots were lost this way: the note beside its list, replaced by the
 * editor alone). Names must be unique.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScreenshotNamesTest {
    @Test fun everyScreenshotHasItsOwnName() {
        val names = ScreenshotTest().screens.map { it.first }
        val twice = names.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        assertTrue("screenshot names listed more than once: $twice", twice.isEmpty())
        assertTrue(names.size > 100)
    }
}
