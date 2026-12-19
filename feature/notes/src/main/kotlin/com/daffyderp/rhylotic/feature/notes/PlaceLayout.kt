package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * A top-level place (Tasks, Web, Settings) with the dock under it: the screen's own bottom inset
 * becomes the dock's. The app's navigation and the screenshot tests both draw places through
 * this, so what is reviewed is what ships.
 */
@Composable
fun PlaceLayout(place: Place, onPlace: (Place) -> Unit, primary: DockPrimary?, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(WindowInsets.navigationBars), contentAlignment = Alignment.TopCenter) {
            // Lists and forms keep a readable measure on wide screens; the Web is a sky and fills it.
            Box(if (place == Place.Web) Modifier.fillMaxSize() else Modifier.widthIn(max = MAX_PLACE_WIDTH).fillMaxSize()) { content() }
        }
        PlacesDock(current = place, onPlace = onPlace, primary = primary)
    }
}

/** Wide enough for a task with its date and flag in view at once, narrow enough to read across. */
private val MAX_PLACE_WIDTH = 720.dp
