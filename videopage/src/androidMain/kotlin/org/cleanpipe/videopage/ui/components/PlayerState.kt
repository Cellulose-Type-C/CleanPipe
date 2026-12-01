package org.cleanpipe.videopage.ui.components

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.text.Subtitle
import kotlinx.coroutines.delay
import org.cleanpipe.videopage.playback.AndroidVideoPlaybackSession
import org.cleanpipe.videopage.playback.PlaybackConsts
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.cleanpipe.videopage.playback.VideoPlaybackSession

@OptIn(UnstableApi::class)
private fun computeCues(
    subtitle: Subtitle?,
    exo: Player,
    captionsEnabled: Boolean,
    positionMs: Long
): List<String> {
    if (!captionsEnabled) return emptyList()
    if (subtitle != null) {
        return subtitle.getCues(positionMs.coerceAtLeast(0L) * 1_000L)
            .mapNotNull { it.text?.toString() }
    }
    return exo.currentCues.cues.mapNotNull { it.text?.toString() }
}

@OptIn(UnstableApi::class)
@Composable
internal actual fun rememberPlayerUiState(player: VideoPlaybackSession?): PlayerUiState {
    val state = remember { PlayerUiState() }
    val exo = (player as? AndroidVideoPlaybackSession)?.exoPlayer
    val activeSubtitle by PlaybackEngine.activeSubtitle.collectAsState()
    val captionsEnabled by PlaybackEngine.captionsEnabled.collectAsState()
    val latestSubtitle by rememberUpdatedState(activeSubtitle)
    val latestCaptionsEnabled by rememberUpdatedState(captionsEnabled)

    DisposableEffect(player) {
        if (player == null || exo == null) {
            state.isPlaying = false
            state.playWhenReady = false
            state.playbackState = PlaybackConsts.STATE_IDLE
            state.hasRenderedFirstFrame = false
            state.cues = emptyList()
            return@DisposableEffect onDispose { }
        }
        state.refresh(player)
        state.cues = computeCues(latestSubtitle, exo, latestCaptionsEnabled, player.currentPosition)
        val listener = object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                state.refresh(player)
                if (!player.isPlaying) {
                    state.cues = computeCues(latestSubtitle, exo, latestCaptionsEnabled, player.currentPosition)
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                state.positionMs = newPosition.positionMs.coerceAtLeast(0L)
                state.cues = computeCues(latestSubtitle, exo, latestCaptionsEnabled, newPosition.positionMs)
            }

            override fun onCues(cueGroup: CueGroup) {
                if (latestSubtitle == null) {
                    state.cues = if (latestCaptionsEnabled) {
                        cueGroup.cues.mapNotNull { it.text?.toString() }
                    } else {
                        emptyList()
                    }
                }
            }

            override fun onRenderedFirstFrame() {
                state.hasRenderedFirstFrame = true
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                state.hasRenderedFirstFrame = false
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) state.hasRenderedFirstFrame = false
            }
        }
        exo.addListener(listener)
        onDispose { exo.removeListener(listener) }
    }
    LaunchedEffect(player, state.isPlaying, activeSubtitle, captionsEnabled) {
        if (player == null || exo == null) {
            state.cues = emptyList()
            return@LaunchedEffect
        }
        state.cues = computeCues(activeSubtitle, exo, captionsEnabled, player.currentPosition)
        while (state.isPlaying) {
            val pos = player.currentPosition
            state.positionMs = pos
            state.bufferedMs = player.bufferedPosition
            state.cues = computeCues(activeSubtitle, exo, captionsEnabled, pos)
            delay(150)
        }
    }
    return state
}
