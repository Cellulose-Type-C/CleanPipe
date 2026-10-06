package org.cleanpipe.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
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

/** The height of a screen's top bar: how far the screen slides up to tuck it away. */
private val HEADER_HEIGHT = 56.dp

/**
 * Slides the whole screen up by the height of its top bar while its lists scroll on to later items,
 * and back down when they scroll back. While the bar moves it takes the scroll, so the content
 * follows the finger exactly; the lists get the room the bar leaves.
 */
@Composable
fun ScrollAwayHeader(enabled: Boolean, content: @Composable () -> Unit) {
    if (!enabled) {
        content()
        return
    }
    val maxPx = with(LocalDensity.current) { HEADER_HEIGHT.toPx() }
    val hidden = remember { mutableFloatStateOf(0f) }
    // Read while measuring: the screen is measured taller only when the bar starts or stops
    // moving, not on every frame of the slide.
    val shifted = remember { derivedStateOf { hidden.floatValue > 0f } }
    val connection = remember(maxPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val before = hidden.floatValue
                val after = (before - available.y).coerceIn(0f, maxPx)
                hidden.floatValue = after
                return Offset(0f, before - after)
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val start = hidden.floatValue
                val target = if (start > maxPx / 2) maxPx else 0f
                if (start != target) animate(start, target) { value, _ -> hidden.floatValue = value }
                return Velocity.Zero
            }
        }
    }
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
                    placeable.place(0, -hidden.floatValue.roundToInt())
                }
            }
    ) { content() }
}
