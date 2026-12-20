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
import androidx.compose.foundation.background
import com.daffyderp.rhylotic.core.designsystem.paperGrain
import androidx.compose.ui.unit.dp

/**
 * A top-level place (Tasks, Web, Settings) with the dock under it: the screen's own bottom inset
 * becomes the dock's. The app's navigation and the screenshot tests both draw places through
 * this, so what is reviewed is what ships.
 */
@Composable
fun PlaceLayout(place: Place, onPlace: (Place) -> Unit, primary: DockPrimary?, initialFanOpen: Boolean = false, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        val capped = place == Place.Tasks || place == Place.Settings
        val pal = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
        Box(
            Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(WindowInsets.navigationBars)
                // A capped column on a wide screen: the paper (grain, lamp glow, vignette) is laid once
                // across the whole window, and the screen inside paints none of its own.
                .then(if (capped) Modifier.background(pal.canvas).paperGrain(pal) else Modifier),
            contentAlignment = Alignment.TopCenter,
        ) {
            // Tasks and Settings keep a readable measure on wide screens; the Web (a sky) and the
            // Notes two-pane fill the window.
            if (capped) androidx.compose.runtime.CompositionLocalProvider(com.daffyderp.rhylotic.core.designsystem.LocalCanvasPainted provides true) {
                Box(Modifier.widthIn(max = MAX_PLACE_WIDTH).fillMaxSize()) { content() }
            } else Box(Modifier.fillMaxSize()) { content() }
        }
        PlacesDock(current = place, onPlace = onPlace, primary = primary, initialFanOpen = initialFanOpen)
    }
}

/** Wide enough for a task with its date and flag in view at once, narrow enough to read across. */
private val MAX_PLACE_WIDTH = 720.dp
