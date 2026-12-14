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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.cleanpipe.extractor.stream.HeatmapMarker
import org.cleanpipe.ui.components.MotionSpecs
import org.cleanpipe.videopage.data.SponsorSegment

/**
 * A progress bar that can be dragged or tapped to seek. The touch area is taller than the track
 * so it is easy to grab; while dragging the track thickens and [onScrub] reports the target.
 *
 * Optionally draws:
 * - YouTube's "Most Replayed" engagement curve above the track ([heatmap], [showHeatmap])
 * - Color-coded SponsorBlock segment overlays and point highlights ([segments])
 * - Subtle chapter divider notches ([chapterStartsMs])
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
    alwaysShowThumb: Boolean = false,
    segments: List<SponsorSegment> = emptyList(),
    chapterStartsMs: List<Long> = emptyList(),
    heatmap: List<HeatmapMarker> = emptyList(),
    showHeatmap: Boolean = false
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val duration by rememberUpdatedState(durationMs)
    val seek by rememberUpdatedState(onSeek)
    val scrub by rememberUpdatedState(onScrub)
    val dragging = dragFraction != null
    val canSeek = durationMs > 0
    val hasHeatmap = showHeatmap && heatmap.size >= 2 && canSeek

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
    val heatmapBandDp by animateDpAsState(
        targetValue = when {
            !hasHeatmap -> 0.dp
            dragging -> 28.dp
            else -> 16.dp
        },
        animationSpec = MotionSpecs.snappySpring(),
        label = "heatmapBand"
    )

    val played = when {
        dragFraction != null -> dragFraction!!
        canSeek -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
        else -> 0f
    }
    val buffered = if (canSeek) (bufferedMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    Canvas(
        modifier
            .fillMaxWidth()
            .height(touchHeight + heatmapBandDp)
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
        val heatmapPx = heatmapBandDp.toPx()
        val touchPx = touchHeight.toPx()
        val top = if (alignTrackToBottom) {
            size.height - barHeight
        } else {
            heatmapPx + (touchPx - barHeight) / 2f
        }
        val radius = CornerRadius(if (alignTrackToBottom) 0f else barHeight / 2)

        if (heatmapPx > 2.dp.toPx() && heatmap.size >= 2 && canSeek) {
            val curveHeight = (top - 2.dp.toPx()).coerceAtMost(heatmapPx + 8.dp.toPx())
            if (curveHeight > 2.dp.toPx()) {
                drawHeatmapCurve(
                    heatmap = heatmap,
                    durationMs = durationMs,
                    baselineY = top,
                    maxHeight = curveHeight,
                    emphasized = dragging
                )
            }
        }

        drawRoundRect(trackColor, Offset(0f, top), Size(size.width, barHeight), radius)
        drawRoundRect(bufferedColor, Offset(0f, top), Size(size.width * buffered, barHeight), radius)
        drawRoundRect(accent, Offset(0f, top), Size(size.width * played, barHeight), radius)

        if (segments.isNotEmpty() && canSeek) {
            val minSegWidth = 2.5.dp.toPx()
            val segRadius = CornerRadius(if (alignTrackToBottom) 0f else barHeight / 3f)
            val pinWidth = 4.dp.toPx()
            val pinExtraHeight = 3.dp.toPx()
            for (segment in segments) {
                val startFrac = (segment.startMs.toFloat() / durationMs).coerceIn(0f, 1f)
                val left = size.width * startFrac
                if (segment.isPointHighlight) {
                    val pinTop = (top - pinExtraHeight / 2f).coerceAtLeast(0f)
                    val pinHeight = (barHeight + pinExtraHeight).coerceAtMost(size.height - pinTop)
                    drawRoundRect(
                        color = Color(segment.category.colorArgb),
                        topLeft = Offset((left - pinWidth / 2f).coerceIn(0f, size.width - pinWidth), pinTop),
                        size = Size(pinWidth, pinHeight),
                        cornerRadius = CornerRadius(pinWidth / 2f)
                    )
                } else {
                    val endFrac = (segment.endMs.toFloat() / durationMs).coerceIn(startFrac, 1f)
                    val segWidth = ((endFrac - startFrac) * size.width)
                        .coerceAtLeast(minSegWidth)
                        .coerceAtMost(size.width - left)
                    if (segWidth > 0f) {
                        drawRoundRect(
                            color = Color(segment.category.colorArgb).copy(alpha = 0.94f),
                            topLeft = Offset(left, top),
                            size = Size(segWidth, barHeight),
                            cornerRadius = segRadius
                        )
                    }
                }
            }
        }

        if (chapterStartsMs.isNotEmpty() && canSeek) {
            val tickWidth = 2.dp.toPx()
            val halfTick = tickWidth / 2f
            val tickColor = Color.Black.copy(alpha = 0.72f)
            for (chapterStart in chapterStartsMs) {
                if (chapterStart <= 0L || chapterStart >= durationMs) continue
                val x = (chapterStart.toFloat() / durationMs) * size.width
                drawRect(
                    color = tickColor,
                    topLeft = Offset((x - halfTick).coerceIn(0f, size.width - tickWidth), top),
                    size = Size(tickWidth, barHeight)
                )
            }
        }

        val thumbRadius = thumbDp.toPx()
        if (thumbRadius > 0.5f) {
            val centerY = top + barHeight / 2
            val minThumbX = thumbRadius.coerceAtMost(size.width / 2f)
            val maxThumbX = (size.width - thumbRadius).coerceAtLeast(minThumbX)
            drawCircle(accent, thumbRadius, Offset((size.width * played).coerceIn(minThumbX, maxThumbX), centerY))
        }
    }
}

private fun DrawScope.drawHeatmapCurve(
    heatmap: List<HeatmapMarker>,
    durationMs: Long,
    baselineY: Float,
    maxHeight: Float,
    emphasized: Boolean
) {
    if (maxHeight <= 1f || durationMs <= 0L) return

    val strokePath = Path()
    val fillPath = Path()
    var prevX = 0f
    var prevY = baselineY

    fillPath.moveTo(0f, baselineY)

    heatmap.forEachIndexed { index, marker ->
        val centerMs = marker.startMillis + marker.durationMillis / 2L
        val x = ((centerMs.toFloat() / durationMs) * size.width).coerceIn(0f, size.width)
        val intensity = marker.intensity.toFloat().coerceIn(0f, 1f)
        val y = baselineY - (intensity * maxHeight)
        if (index == 0) {
            strokePath.moveTo(x, y)
            fillPath.lineTo(x, y)
        } else {
            val midX = (prevX + x) / 2f
            val midY = (prevY + y) / 2f
            strokePath.quadraticTo(prevX, prevY, midX, midY)
            fillPath.quadraticTo(prevX, prevY, midX, midY)
        }
        prevX = x
        prevY = y
    }

    strokePath.lineTo(prevX, prevY)
    fillPath.lineTo(prevX, prevY)
    fillPath.lineTo(size.width, baselineY)
    fillPath.close()

    drawPath(
        path = fillPath,
        color = Color.White.copy(alpha = if (emphasized) 0.42f else 0.28f)
    )
    drawPath(
        path = strokePath,
        color = Color.White.copy(alpha = if (emphasized) 0.82f else 0.54f),
        style = Stroke(width = 1.3.dp.toPx())
    )
}
