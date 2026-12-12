package org.cleanpipe.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Shared GPU-friendly motion tokens modeled after Material 3 emphasized curves and native
 * spring physics so every surface in CleanPipe moves with the same weight and responsiveness.
 */
object MotionSpecs {
    /** Material 3 Emphasized Decelerate — snappy start, buttery settle. */
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

    /** Material 3 Emphasized Accelerate — quick, clean exits. */
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    fun <T> snappySpring() = spring<T>(dampingRatio = 0.82f, stiffness = 520f)

    fun <T> smoothSpring() = spring<T>(dampingRatio = 0.88f, stiffness = 420f)

    fun <T> pressSpring() = spring<T>(dampingRatio = 0.65f, stiffness = 680f)

    fun <T> stateFade(durationMs: Int = 200) = tween<T>(
        durationMillis = durationMs,
        easing = EmphasizedDecelerate
    )
}

/**
 * Pure GPU press-scale feedback bound to an existing [interactionSource] so it never steals
 * touches or triggers layout passes. Pair with `clickable(interactionSource = ...)` or
 * `combinedClickable(interactionSource = ...)`.
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
    enabled: Boolean = true
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) pressedScale else 1f,
        animationSpec = MotionSpecs.pressSpring(),
        label = "pressScale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Subtle GPU spring pop whenever [active] transitions from false to true (e.g. Like / Subscribe).
 */
fun Modifier.springPop(
    active: Boolean,
    peakScale: Float = 1.18f
): Modifier = composed {
    val scale = remember { Animatable(1f) }
    val previous = remember { androidx.compose.runtime.mutableStateOf(active) }
    LaunchedEffect(active) {
        if (active && !previous.value) {
            scale.snapTo(0.86f)
            scale.animateTo(peakScale, tween(90, easing = MotionSpecs.EmphasizedDecelerate))
            scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 520f))
        }
        previous.value = active
    }
    graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}
