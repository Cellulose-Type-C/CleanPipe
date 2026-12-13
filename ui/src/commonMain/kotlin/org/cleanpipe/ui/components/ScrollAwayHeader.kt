package org.cleanpipe.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The height of a screen's top bar: how far the screen slides up to tuck it away. */
private val HEADER_HEIGHT = 56.dp

/**
 * Incremented when the user taps the already-active bottom tab at its root, letting the tab
 * smoothly scroll back to the top and restore its header.
 */
val LocalTabReselectTicks = compositionLocalOf { 0 }

/** Controls the enclosing [ScrollAwayHeader] so screens can reveal the bar on tab/category changes. */
@Stable
class ScrollAwayHeaderState internal constructor(
    private val hiddenPx: androidx.compose.runtime.MutableFloatState,
    private val scope: CoroutineScope
) {
    private var settleJob: Job? = null

    /** While true, nested scrolls will not tuck the header away (e.g. while typing in search). */
    var locked: Boolean by mutableStateOf(false)

    val offsetPx: Float get() = hiddenPx.floatValue

    /** Smoothly brings the header back into view. */
    fun expand() {
        val start = hiddenPx.floatValue
        if (start <= 0.5f) {
            hiddenPx.floatValue = 0f
            return
        }
        settleJob?.cancel()
        settleJob = scope.launch {
            animate(start, 0f, animationSpec = MotionSpecs.smoothSpring()) { value, _ ->
                hiddenPx.floatValue = value
            }
        }
    }

    internal fun cancelAnimation() {
        settleJob?.cancel()
        settleJob = null
    }
}

private val NoOpScrollAwayHeaderState = ScrollAwayHeaderState(
    hiddenPx = mutableFloatStateOf(0f),
    scope = CoroutineScope(Job())
)

/** Allows nested screens to expand their [ScrollAwayHeader] when switching categories or reselecting tabs. */
val LocalScrollAwayHeader = staticCompositionLocalOf { NoOpScrollAwayHeaderState }

/**
 * Slides the screen up by the height of its top bar while a scrollable list moves down,
 * and smoothly reveals it when scrolling back up.
 *
 * Hiding reacts in [NestedScrollConnection.onPostScroll] only to delta the list actually consumed,
 * so short/non-scrollable lists never awkwardly hide their top bar, and revealing in [onPreScroll]
 * does not steal scroll from pull-to-refresh gestures. Placement uses a GPU graphics layer.
 */
@Composable
fun ScrollAwayHeader(enabled: Boolean, content: @Composable () -> Unit) {
    if (!enabled) {
        content()
        return
    }
    val maxPx = with(LocalDensity.current) { HEADER_HEIGHT.toPx() }
    val hidden = remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val headerState = remember(hidden, scope) { ScrollAwayHeaderState(hidden, scope) }
    val shifted = remember { derivedStateOf { hidden.floatValue > 0.5f } }

    val connection = remember(maxPx, headerState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (headerState.locked) return Offset.Zero
                // Only reveal on upward scroll; never steal pull-down delta from PullToRefresh.
                if (available.y > 0f && hidden.floatValue > 0f) {
                    headerState.cancelAnimation()
                    hidden.floatValue = (hidden.floatValue - available.y).coerceIn(0f, maxPx)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (headerState.locked) return Offset.Zero
                // Only tuck away when the list actually scrolled down (consumed.y < 0).
                if (consumed.y < 0f && hidden.floatValue < maxPx) {
                    headerState.cancelAnimation()
                    hidden.floatValue = (hidden.floatValue - consumed.y).coerceIn(0f, maxPx)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (headerState.locked) return Velocity.Zero
                val start = hidden.floatValue
                val target = if (start > maxPx / 2f) maxPx else 0f
                if (start != target) {
                    headerState.cancelAnimation()
                    animate(start, target, animationSpec = MotionSpecs.smoothSpring()) { value, _ ->
                        hidden.floatValue = value
                    }
                }
                return Velocity.Zero
            }
        }
    }

    CompositionLocalProvider(LocalScrollAwayHeader provides headerState) {
        Box(
            Modifier
                .nestedScroll(connection)
                .layout { measurable, constraints ->
                    val grown = if (shifted.value && constraints.hasBoundedHeight) {
                        val height = constraints.maxHeight + maxPx.roundToInt()
                        constraints.copy(minHeight = height, maxHeight = height)
                    } else {
                        constraints
                    }
                    val placeable = measurable.measure(grown)
                    layout(placeable.width, constraints.maxHeight) {
                        placeable.placeRelativeWithLayer(0, 0) {
                            translationY = -hidden.floatValue
                        }
                    }
                }
        ) { content() }
    }
}
