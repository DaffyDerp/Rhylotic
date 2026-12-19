package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import com.daffyderp.rhylotic.core.data.garden.GardenData
import com.daffyderp.rhylotic.feature.notes.garden.GardenActions
import com.daffyderp.rhylotic.feature.notes.garden.GardenContent
import com.daffyderp.rhylotic.feature.notes.garden.GardenUi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class GardenUiTest {
    @get:Rule val compose = createComposeRule()
    private val data = SampleGarden.data()

    @Test fun tappingAPlantShowsWhoseNoteItIsAndOpensIt() {
        var opened: String? = null
        compose.setContent { GardenContent(GardenUi.Ready(data), SampleGarden.day, cat = true, southern = false, animate = false, actions = GardenActions(onOpenNote = { opened = it })) }
        val shop = data.plants.first { it.title == "Shop hours" }
        // Plants in beds are buttons TalkBack reads as "title, state, links…".
        compose.onNodeWithContentDescription(shop.label).performClick()
        compose.onNodeWithText("Shop hours", useUnmergedTree = true)
        compose.onNodeWithText("Open note").performClick()
        assertEquals(shop.id, opened)
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(androidx.compose.ui.test.hasText("Open note")).fetchSemanticsNodes().isEmpty())
    }

    @Test fun theSceneDescribesItselfAndTheCatCanBePetted() {
        compose.setContent { GardenContent(GardenUi.Ready(data), SampleGarden.winterNight, cat = true, southern = false, animate = false, actions = GardenActions()) }
        val scene = compose.onNode(hasContentDescription("A corner of the garden", substring = true)).fetchSemanticsNode()
        val words = scene.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].joinToString()
        assertTrue(words, "winter, snowing" in words && "asleep" in words && data.featured.first().title in words)
        compose.onNodeWithContentDescription("The cat").performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test fun beyondTheCornerEveryNoteIsInABed() {
        compose.setContent { GardenContent(GardenUi.Ready(data), SampleGarden.day, cat = false, southern = false, animate = false, actions = GardenActions()) }
        val last = data.beds.last().plants.last()
        compose.onAllNodes(hasScrollAction())[0].performScrollToNode(hasContentDescription("Open field, ", substring = true))
        compose.onNode(hasContentDescription("Open field, 3 plants")).assertExists() // a bed reads as one heading
        compose.onNode(hasContentDescription(last.label)).assertExists()
        // No cat when it's turned off.
        assertTrue(compose.onAllNodes(hasContentDescription("The cat")).fetchSemanticsNodes().isEmpty())
    }

    @Test fun emptyLoadingAndFailedStatesSayWhatIsHappening() {
        var retried = 0
        var ui: GardenUi by androidx.compose.runtime.mutableStateOf<GardenUi>(GardenUi.Ready(GardenData.EMPTY))
        // Inspection mode stills the spinner, which would otherwise keep the test from settling.
        compose.setContent { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) { GardenContent(ui, SampleGarden.springMorning, cat = true, southern = false, animate = false, actions = GardenActions(onRetry = { retried++ })) } }
        compose.onNodeWithText("Your first note will grow here.").assertExists()
        ui = GardenUi.Loading
        compose.onNodeWithText("Planting your notes…", substring = true).assertExists()
        ui = GardenUi.Failed("The garden couldn't be planted: boom.")
        compose.onNodeWithText("Try again").performClick()
        assertEquals(1, retried)
    }
}
