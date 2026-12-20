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
 * A top-level place (Tasks, Web, Settings, and Notes on wide screens) with the dock under it: the
 * screen's own bottom inset becomes the dock's. The app's navigation and the screenshot tests both
 * draw places through this, so what is reviewed is what ships.
 *
 * [showDock] false lets the dock give way (wide Notes while choosing notes: the selection's own
 * actions take the bottom of the list pane, so the window never shows two bottom bars). The
 * content then reaches the window's bottom and keeps the gesture-bar inset for itself.
 */
@Composable
fun PlaceLayout(
    place: Place,
    onPlace: (Place) -> Unit,
    primary: DockPrimary?,
    initialFanOpen: Boolean = false,
    showDock: Boolean = true,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.weight(1f).fillMaxWidth().then(if (showDock) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier),
            contentAlignment = Alignment.TopCenter,
        ) {
            // Tasks and Settings keep a readable measure on wide screens; the Web (a sky) and the
            // Notes two-pane fill the window.
            Box(if (place == Place.Tasks || place == Place.Settings) Modifier.widthIn(max = MAX_PLACE_WIDTH).fillMaxSize() else Modifier.fillMaxSize()) { content() }
        }
        if (showDock) PlacesDock(current = place, onPlace = onPlace, primary = primary, initialFanOpen = initialFanOpen)
    }
}

/** Wide enough for a task with its date and flag in view at once, narrow enough to read across. */
private val MAX_PLACE_WIDTH = 720.dp
