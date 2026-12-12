package org.cleanpipe.videopage.ui.sections

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.cleanpipe.ui.components.MotionSpecs

/**
 * A progress bar that can be dragged or tapped to seek. The touch area is taller than the track
 * so it is easy to grab; while dragging the track thickens and [onScrub] reports the target.
 */
@Composable
internal fun SeekBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    accent: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onScrub: (Long?) -> Unit = {},
    trackColor: Color = Color.White.copy(alpha = 0.28f),
    bufferedColor: Color = Color.White.copy(alpha = 0.45f),
    trackHeight: Dp = 3.dp,
    touchHeight: Dp = 24.dp,
    alignTrackToBottom: Boolean = false,
    alwaysShowThumb: Boolean = false
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val duration by rememberUpdatedState(durationMs)
    val seek by rememberUpdatedState(onSeek)
    val scrub by rememberUpdatedState(onScrub)
    val dragging = dragFraction != null
    val height by animateDpAsState(
        targetValue = if (dragging) trackHeight * 2 else trackHeight,
        animationSpec = MotionSpecs.snappySpring(),
        label = "trackHeight"
    )
    val thumbDp by animateDpAsState(
        targetValue = when {
            dragging -> 8.dp
            alwaysShowThumb -> 6.dp
            else -> 0.dp
        },
        animationSpec = MotionSpecs.snappySpring(),
        label = "thumbRadius"
    )
    val canSeek = durationMs > 0

    val played = when {
        dragFraction != null -> dragFraction!!
        canSeek -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
        else -> 0f
    }
    val buffered = if (canSeek) (bufferedMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    Canvas(
        modifier
            .fillMaxWidth()
            .height(touchHeight)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(played, 0f..1f)
                if (canSeek) {
                    setProgress { target ->
                        seek((target.coerceIn(0f, 1f) * duration).toLong())
                        true
                    }
                }
            }
            .pointerInput(canSeek) {
                if (!canSeek) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragFraction = (offset.x / size.width).coerceIn(0f, 1f)
                        scrub((dragFraction!! * duration).toLong())
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                        scrub((dragFraction!! * duration).toLong())
                    },
                    onDragEnd = {
                        dragFraction?.let { seek((it * duration).toLong()) }
                        dragFraction = null
                        scrub(null)
                    },
                    onDragCancel = {
                        dragFraction = null
                        scrub(null)
                    }
                )
            }
            .pointerInput(canSeek) {
                if (!canSeek) return@pointerInput
                detectTapGestures { offset -> seek(((offset.x / size.width).coerceIn(0f, 1f) * duration).toLong()) }
            }
    ) {
        val barHeight = height.toPx()
        val top = if (alignTrackToBottom) size.height - barHeight else (size.height - barHeight) / 2
        val radius = CornerRadius(if (alignTrackToBottom) 0f else barHeight / 2)
        drawRoundRect(trackColor, Offset(0f, top), Size(size.width, barHeight), radius)
        drawRoundRect(bufferedColor, Offset(0f, top), Size(size.width * buffered, barHeight), radius)
        drawRoundRect(accent, Offset(0f, top), Size(size.width * played, barHeight), radius)
        val thumbRadius = thumbDp.toPx()
        if (thumbRadius > 0.5f) {
            val centerY = top + barHeight / 2
            val minThumbX = thumbRadius.coerceAtMost(size.width / 2f)
            val maxThumbX = (size.width - thumbRadius).coerceAtLeast(minThumbX)
            drawCircle(accent, thumbRadius, Offset((size.width * played).coerceIn(minThumbX, maxThumbX), centerY))
        }
    }
}
