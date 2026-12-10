package com.faah.recorder.ui.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/**
 * The app's only source of easing, duration and spring values. Every animation picks one of these.
 *
 * Entering or exiting: [EaseOut]. Moving on screen: [EaseInOut]. Never ease-in for UI.
 * Anything the user touches or can interrupt: [settle] (critically damped spring, no bounce).
 * Keep UI motion under 300 ms; press feedback 100–160 ms.
 */
object Motion {
    val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    val EaseInOut = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)
    val EaseDrawer = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    const val PRESS_MS = 120
    const val FAST_MS = 180
    const val BASE_MS = 240
    const val SCREEN_MS = 300

    /** Press feedback and tiny state flips (a check mark, an icon swap). */
    fun <T> press(): FiniteAnimationSpec<T> = tween(PRESS_MS, easing = EaseOut)

    /** Chips, toasts, small popovers, color changes on selection. */
    fun <T> fast(): FiniteAnimationSpec<T> = tween(FAST_MS, easing = EaseOut)

    /** Content swaps, bars that slide in, panels. */
    fun <T> base(): FiniteAnimationSpec<T> = tween(BASE_MS, easing = EaseOut)

    /** Something already on screen moving to a new place. */
    fun <T> move(): FiniteAnimationSpec<T> = tween(BASE_MS, easing = EaseInOut)

    /** Screen-to-screen navigation. */
    fun <T> screen(): FiniteAnimationSpec<T> = tween(SCREEN_MS, easing = EaseDrawer)

    /** Interruptible default for anything touchable: critically damped, about 0.35 s to settle. */
    fun <T> settle(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 400f)

    /** Only after a gesture that carried momentum (a flick, a drag release). */
    fun <T> flick(): AnimationSpec<T> = spring(dampingRatio = 0.8f, stiffness = 400f)

    const val PRESSED_SCALE = 0.97f
}

/**
 * Shrinks the element the instant a finger lands and springs back on release, so the UI answers on
 * press instead of on click. Pass the same [interactionSource] given to `clickable`/`combinedClickable`.
 */
fun Modifier.pressScale(interactionSource: InteractionSource, pressedScale: Float = Motion.PRESSED_SCALE): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (pressed) Motion.press() else Motion.settle(),
        label = "press-scale",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
