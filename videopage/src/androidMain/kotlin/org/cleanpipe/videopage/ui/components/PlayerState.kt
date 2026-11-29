package org.cleanpipe.videopage.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import kotlinx.coroutines.delay
import org.cleanpipe.videopage.playback.AndroidVideoPlaybackSession
import org.cleanpipe.videopage.playback.PlaybackConsts
import org.cleanpipe.videopage.playback.VideoPlaybackSession

@Composable
internal actual fun rememberPlayerUiState(player: VideoPlaybackSession?): PlayerUiState {
    val state = remember { PlayerUiState() }
    val exo = (player as? AndroidVideoPlaybackSession)?.exoPlayer
    DisposableEffect(player) {
        if (player == null || exo == null) {
            state.isPlaying = false
            state.playbackState = PlaybackConsts.STATE_IDLE
            state.hasRenderedFirstFrame = false
            state.cues = emptyList()
            return@DisposableEffect onDispose { }
        }
        state.refresh(player)
        state.cues = exo.currentCues.cues.mapNotNull { it.text?.toString() }
        val listener = object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                state.refresh(player)
            }

            override fun onCues(cueGroup: CueGroup) {
                state.cues = cueGroup.cues.mapNotNull { it.text?.toString() }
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
    LaunchedEffect(player, state.isPlaying) {
        while (player != null && state.isPlaying) {
            state.positionMs = player.currentPosition
            state.bufferedMs = player.bufferedPosition
            delay(250)
        }
    }
    return state
}
