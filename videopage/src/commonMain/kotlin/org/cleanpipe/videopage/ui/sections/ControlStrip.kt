package org.cleanpipe.videopage.ui.sections

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_fullscreen
import org.cleanpipe.videopage.resources.vp_pause
import org.cleanpipe.videopage.resources.vp_play
import org.cleanpipe.videopage.resources.vp_replay
import org.cleanpipe.videopage.resources.vp_seek_back
import org.cleanpipe.videopage.resources.vp_seek_forward
import org.cleanpipe.videopage.data.Formats
import org.cleanpipe.ui.components.MotionSpecs
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.videopage.ui.components.PlayerUiState
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.videopage.ui.theme.PageIcons

/** The compact playback strip attached under the video (portrait only). */
@Composable
internal fun ControlStrip(
    state: PlayerUiState,
    enabled: Boolean,
    seekStepMs: Long,
    /** The play button alone also works for a video that waits for it, as while Play mode plays. */
    playEnabled: Boolean = enabled,
    expectPlaying: Boolean = false,
    onPlayPause: () -> Unit,
    onSeekBy: (Int) -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPageColors.current
    val seekAlpha by animateFloatAsState(
        targetValue = if (enabled && !state.isLive) 1f else DISABLED_ALPHA,
        animationSpec = MotionSpecs.stateFade(180),
        label = "seekAlpha"
    )
    val playAlpha by animateFloatAsState(
        targetValue = if (playEnabled) 1f else DISABLED_ALPHA,
        animationSpec = MotionSpecs.stateFade(180),
        label = "playAlpha"
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(colors.strip)
            .drawBehind {
                drawLine(colors.divider, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
            }
    ) {
        Box(Modifier.align(Alignment.CenterStart).padding(start = 16.dp)) {
            if (state.isLive) {
                LiveBadge()
            } else {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = colors.textPrimary, fontWeight = FontWeight.Medium)) {
                            append(Formats.durationMs(state.positionMs))
                        }
                        withStyle(SpanStyle(color = colors.textSecondary)) {
                            append(" / ")
                            append(Formats.durationMs(state.durationMs))
                        }
                    },
                    fontSize = 12.sp
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.Center)
        ) {
            val seconds = (seekStepMs / 1000).toInt()
            Box(Modifier.graphicsLayer { alpha = seekAlpha }) {
                SeekButton(back = true, seconds = seconds, enabled = enabled && !state.isLive) { onSeekBy(-1) }
            }
            Box(Modifier.graphicsLayer { alpha = playAlpha }) {
                PlayPauseButton(state, playEnabled, expectPlaying, onPlayPause)
            }
            Box(Modifier.graphicsLayer { alpha = seekAlpha }) {
                SeekButton(back = false, seconds = seconds, enabled = enabled && !state.isLive) { onSeekBy(1) }
            }
        }
        StripIconButton(
            PageIcons.Fullscreen,
            stringResource(Res.string.vp_fullscreen),
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
            iconSize = 20,
            onClick = onToggleFullscreen
        )
    }
}

@Composable
private fun PlayPauseButton(
    state: PlayerUiState,
    enabled: Boolean,
    expectPlaying: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalPageColors.current
    val showPause = !state.hasEnded && (state.playWhenReady || expectPlaying)
    val icon = when {
        state.hasEnded -> PageIcons.Replay
        showPause -> PageIcons.Pause
        else -> PageIcons.Play
    }
    val label = stringResource(
        when {
            state.hasEnded -> Res.string.vp_replay
            showPause -> Res.string.vp_pause
            else -> Res.string.vp_play
        }
    )
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .pressScale(interactionSource, pressedScale = 0.88f, enabled = enabled)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                onClickLabel = label,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.playButton)
        ) {
            AnimatedContent(
                targetState = icon,
                transitionSpec = {
                    (fadeIn(tween(120)) + scaleIn(initialScale = 0.7f)) togetherWith
                        (fadeOut(tween(90)) + scaleOut(targetScale = 0.7f))
                },
                label = "playPause"
            ) { target ->
                Icon(target, contentDescription = label, tint = colors.onPlayButton, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** ⏪/⏩ seek button without numeric step overlay inside the icon. */
@Composable
internal fun SeekButton(
    back: Boolean,
    seconds: Int,
    size: Int = 44,
    enabled: Boolean = true,
    tint: Color = LocalPageColors.current.icon,
    onClick: () -> Unit
) {
    val description = stringResource(if (back) Res.string.vp_seek_back else Res.string.vp_seek_forward, seconds)
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size.dp)
            .pressScale(interactionSource, pressedScale = 0.88f, enabled = enabled)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                onClickLabel = description,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        val iconSize = (size * 0.55f).dp
        Icon(
            if (back) PageIcons.SeekBack else PageIcons.SeekForward,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
internal fun StripIconButton(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    iconSize: Int = 22,
    tint: Color = LocalPageColors.current.icon,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(44.dp)
            .pressScale(interactionSource, pressedScale = 0.88f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClickLabel = description,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(iconSize.dp))
    }
}

private const val DISABLED_ALPHA = 0.4f
