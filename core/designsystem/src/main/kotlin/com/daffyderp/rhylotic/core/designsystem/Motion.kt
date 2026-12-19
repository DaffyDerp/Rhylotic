package com.daffyderp.rhylotic.core.designsystem

import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.os.Build
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset

/**
 * Motion tokens (DESIGN.md §7). Springs for everything that moves; tweens only for fades.
 * Stiffness and damping are tuned by feel on a 120 Hz screen: snappy answers a finger at once,
 * settle carries cards and sheets, gentle carries large shared-element moves, lively is for the
 * small moments of delight (the ink tick, the pin ribbon) and is allowed to overshoot.
 */
object RhyMotion {
    fun <T> snappy(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.86f, stiffness = 700f)
    fun <T> settle(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.82f, stiffness = 380f)
    fun <T> gentle(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.9f, stiffness = 180f)
    fun <T> lively(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.6f, stiffness = 500f)
    fun <T> fadeIn(): FiniteAnimationSpec<T> = tween(160, easing = FastOutSlowInEasing)
    fun <T> fadeOut(): FiniteAnimationSpec<T> = tween(120, easing = FastOutSlowInEasing)

    /** Springs for layout offsets in lists (item placement). */
    val placement: FiniteAnimationSpec<IntOffset> = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset(1, 1))

    /** Delay between items in a staggered entrance, and how many items stagger at most. */
    const val STAGGER_MS = 22
    const val STAGGER_MAX = 10
}

/**
 * True when the system's animator scale is 0 ("Remove animations"): springs snap, ambient motion
 * stops. Also true under Robolectric, where an endless ambient animation would never let a UI
 * test settle.
 */
@Composable
fun reducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Build.FINGERPRINT == "robolectric" ||
            runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) == 0f
    }
}

/** A press answers with a small spring scale, the way paper gives under a fingertip. */
fun Modifier.pressScale(interaction: InteractionSource, pressed: Float = 0.975f): Modifier = composed {
    val isPressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) pressed else 1f, RhyMotion.snappy(), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Haptics on key actions only (DESIGN.md §7), never on scroll. */
@Stable
class RhyHaptics internal constructor(private val view: android.view.View) {
    /** A tick: checking a box, choosing a chip, a snap point. */
    fun tick() { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }

    /** A firmer confirmation: saving, reaching a goal, a successful unlock. */
    fun confirm() {
        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    }

    /** The start of a drag. */
    fun lift() { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }

    /** Something refused: wrong passphrase, an action that can't be done. */
    fun reject() {
        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
    }
}

@Composable
fun rememberHaptics(): RhyHaptics {
    val view = LocalView.current
    return remember(view) { RhyHaptics(view) }
}
