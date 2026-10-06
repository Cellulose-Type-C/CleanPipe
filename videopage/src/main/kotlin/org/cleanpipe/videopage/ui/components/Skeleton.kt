package org.cleanpipe.videopage.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.cleanpipe.videopage.ui.theme.LocalPageColors

/** A soft light band that sweeps across a placeholder while content loads. */
internal fun Modifier.shimmer(): Modifier = composed {
    val colors = LocalPageColors.current
    val highlight = if (colors.isDark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.6f)
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerProgress"
    )
    background(colors.skeleton).drawWithCache {
        val band = size.width * 0.6f
        onDrawBehind {
            val start = -band + (size.width + 2 * band) * progress
            drawRect(
                Brush.linearGradient(
                    colors = listOf(Color.Transparent, highlight, Color.Transparent),
                    start = Offset(start, 0f),
                    end = Offset(start + band, 0f)
                )
            )
        }
    }
}

/** A placeholder block with the shimmer. */
@Composable
internal fun Skeleton(
    modifier: Modifier,
    shape: Shape = RoundedCornerShape(6.dp)
) {
    Box(modifier.clip(shape).shimmer())
}

@Composable
internal fun SkeletonLine(width: Dp, height: Dp, modifier: Modifier = Modifier) {
    Skeleton(modifier.size(width, height), RoundedCornerShape(height / 2))
}
