package org.cleanpipe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.cleanpipe.ui.Formats
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.resources.Res
import org.cleanpipe.ui.resources.ui_live
import org.cleanpipe.ui.resources.ui_shorts
import org.cleanpipe.ui.theme.LIVE_RED
import org.cleanpipe.ui.theme.LocalUiColors
import org.jetbrains.compose.resources.stringResource

/** How big the corner badge and the watched bar are, which differs between full-width and small thumbnails. */
enum class ThumbnailScale(val badgeFont: Float, val badgeMargin: Dp, val barHeight: Dp) {
    LARGE(12f, 8.dp, 4.dp),
    SMALL(11.5f, 5.dp, 3.dp)
}

/**
 * A video's thumbnail with its duration (or LIVE) badge in the corner and, when it was partly
 * watched, a bar along the bottom showing how far. [modifier] gives the size.
 */
@Composable
fun VideoThumbnail(
    video: VideoItem,
    modifier: Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
    scale: ThumbnailScale = ThumbnailScale.SMALL
) {
    val colors = LocalUiColors.current
    Box(modifier.clip(shape).background(colors.skeleton)) {
        if (video.thumbnailUrl != null) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        val badge = when {
            video.isLive -> stringResource(Res.string.ui_live)
            video.durationSeconds > 0 -> Formats.duration(video.durationSeconds)
            video.isShort -> stringResource(Res.string.ui_shorts)
            else -> null
        }
        if (badge != null) {
            Text(
                badge,
                color = Color.White.copy(alpha = 0.90f),
                fontSize = scale.badgeFont.sp,
                fontWeight = if (video.isLive) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = scale.badgeMargin, bottom = scale.badgeMargin + if (video.progress > 0f) scale.barHeight else 0.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (video.isLive) LIVE_RED.copy(alpha = 0.90f) else Color.Black.copy(alpha = 0.70f))
                    .padding(horizontal = if (scale == ThumbnailScale.LARGE) 6.dp else 5.dp, vertical = 2.dp)
            )
        }
        if (video.progress > 0f) {
            WatchedBar(video.progress, scale.barHeight, Modifier.align(Alignment.BottomStart))
        }
    }
}

/** How much of a video was watched, along the bottom of its thumbnail. */
@Composable
private fun WatchedBar(progress: Float, height: Dp, modifier: Modifier) {
    val colors = LocalUiColors.current
    Box(modifier.fillMaxWidth().height(height).background(Color.White.copy(alpha = 0.22f))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(colors.accent.copy(alpha = 0.88f)))
    }
}
