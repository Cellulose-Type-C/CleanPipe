package org.cleanpipe.videopage.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.videopage.R
import org.cleanpipe.videopage.ui.components.PlayerUiState
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.videopage.ui.theme.PageIcons

/**
 * The text and buttons of the floating mini player. The video itself is drawn by the page layer
 * in the [videoWidth] gap on the left, so it can grow into the full player without restarting.
 */
@Composable
internal fun MiniPlayerBar(
    title: String,
    channel: String,
    state: PlayerUiState,
    videoWidth: Dp,
    onPlayPause: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPageColors.current
    Box(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(end = 4.dp)) {
            Spacer(Modifier.width(videoWidth + 14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (channel.isNotEmpty()) {
                    Text(channel, color = colors.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            StripIconButton(
                if (state.playWhenReady && !state.hasEnded) PageIcons.Pause else PageIcons.Play,
                stringResource(if (state.playWhenReady && !state.hasEnded) R.string.vp_pause else R.string.vp_play),
                onClick = onPlayPause
            )
            StripIconButton(PageIcons.Close, stringResource(R.string.vp_close), onClick = onClose)
        }
        // Progress along the bottom edge of the card.
        val progress = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(2.dp)
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .background(colors.accent)
            )
        }
    }
}
