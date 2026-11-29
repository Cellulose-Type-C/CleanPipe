package org.cleanpipe.videopage.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_close
import org.cleanpipe.videopage.resources.vp_pause
import org.cleanpipe.videopage.resources.vp_play
import org.cleanpipe.videopage.resources.vp_replay
import org.cleanpipe.videopage.resources.vp_seek_back
import org.cleanpipe.videopage.resources.vp_seek_forward
import org.cleanpipe.videopage.ui.components.PlayerUiState
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.videopage.ui.theme.PageIcons
import org.jetbrains.compose.resources.stringResource

/**
 * Controls of the floating video card. The live video occupies the top; close sits over it and
 * seek/play controls sit below. The containing page layer owns expansion and swipe gestures.
 */
@Composable
internal fun MiniPlayerBar(
    state: PlayerUiState,
    seekStepMs: Long,
    onSeekBy: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val seekSeconds = (seekStepMs / 1000).coerceAtLeast(1L)
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(2.dp)
                .size(36.dp)
                .clip(CircleShape)
                .clickable(
                    onClickLabel = stringResource(Res.string.vp_close),
                    role = Role.Button,
                    onClick = onClose
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    PageIcons.Close,
                    contentDescription = stringResource(Res.string.vp_close),
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MiniSeekButton(
                icon = PageIcons.SeekBack,
                back = true,
                label = stringResource(Res.string.vp_seek_back, seekSeconds),
                seconds = seekSeconds,
                enabled = !state.isLive,
                onClick = { onSeekBy(-seekStepMs) }
            )
            StripIconButton(
                icon = when {
                    state.hasEnded -> PageIcons.Replay
                    state.playWhenReady -> PageIcons.Pause
                    else -> PageIcons.Play
                },
                description = stringResource(
                    when {
                        state.hasEnded -> Res.string.vp_replay
                        state.playWhenReady -> Res.string.vp_pause
                        else -> Res.string.vp_play
                    }
                ),
                iconSize = 28,
                onClick = onPlayPause
            )
            MiniSeekButton(
                icon = PageIcons.SeekForward,
                back = false,
                label = stringResource(Res.string.vp_seek_forward, seekSeconds),
                seconds = seekSeconds,
                enabled = !state.isLive,
                onClick = { onSeekBy(seekStepMs) }
            )
        }
    }
}

@Composable
private fun MiniSeekButton(
    icon: ImageVector,
    back: Boolean,
    label: String,
    seconds: Long,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalPageColors.current
    Box(
        Modifier
            .size(44.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .semantics { contentDescription = label }
            .clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = colors.icon, modifier = Modifier.size(24.dp))
        Text(
            seconds.toString(),
            color = colors.icon,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 9.sp,
            modifier = Modifier.offset(x = if (back) 0.5.dp else (-0.5).dp, y = 1.dp)
        )
    }
}
