package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Shared-element transitions across modules (DESIGN.md §7). The app wraps its NavHost in a
 * SharedTransitionLayout and gives each destination its AnimatedVisibilityScope through these
 * locals; screens mark the element that should fly between them with [sharedElement]. Where the
 * locals are absent (previews, tests, the two-pane layout) the modifier does nothing.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalNavAnimatedScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Keys shared between screens. */
object SharedKeys {
    fun note(id: String) = "note-$id"
}

@OptIn(ExperimentalSharedTransitionApi::class)
private val GentleBounds = BoundsTransform { _: Rect, _: Rect -> spring(dampingRatio = 0.9f, stiffness = 260f) }

/**
 * The surface that morphs between screens: a note card grows into the editor's page. Bounds
 * follow a gentle spring; content cross-fades inside, clipped to the card's corners.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.sharedElement(key: String): Modifier = composed {
    val transition = LocalSharedTransitionScope.current
    val scope = LocalNavAnimatedScope.current
    if (transition == null || scope == null) return@composed this
    with(transition) {
        this@composed.sharedBounds(
            rememberSharedContentState(key),
            animatedVisibilityScope = scope,
            enter = fadeIn(RhyMotion.fadeIn()),
            exit = fadeOut(RhyMotion.fadeOut()),
            boundsTransform = GentleBounds,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(RhyShapes.card),
        )
    }
}

/**
 * A list's staggered entrance (DESIGN.md §7): the first items rise 12dp and fade in, 22ms apart.
 * Only items that appear while the list itself is first appearing animate; scrolling back later
 * doesn't replay it. Previews, tests and "Remove animations" get the list at rest.
 */
class Stagger internal constructor() {
    internal var entering by mutableStateOf(true)
}

@Composable
fun rememberStagger(): Stagger {
    val stagger = remember { Stagger() }
    LaunchedEffect(stagger) { delay(700); stagger.entering = false }
    return stagger
}

fun Modifier.staggered(stagger: Stagger, index: Int): Modifier = composed {
    val still = LocalInspectionMode.current || reducedMotion()
    val animate = !still && stagger.entering && index < RhyMotion.STAGGER_MAX
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    val rise = with(LocalDensity.current) { 12.dp.toPx() }
    if (animate) LaunchedEffect(Unit) {
        delay(index * RhyMotion.STAGGER_MS.toLong())
        progress.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 320f))
    }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * rise
    }
}
