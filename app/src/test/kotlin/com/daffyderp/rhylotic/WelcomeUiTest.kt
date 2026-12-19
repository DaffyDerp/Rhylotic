package com.daffyderp.rhylotic

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-hdpi")
class WelcomeUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun bothChoicesAreReachableAtTheLargestText() {
        var picked = ""
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, 2f)) {
                RhyloticTheme { WelcomeContent(onImport = { picked = "import" }, onStartFresh = { picked = "fresh" }) }
            }
        }
        compose.onNodeWithText("Start with a blank page").performScrollTo().performClick()
        assertEquals("fresh", picked)
        compose.onNodeWithText("Import from Libraries 2").performScrollTo().performClick()
        assertEquals("import", picked)
    }
}
