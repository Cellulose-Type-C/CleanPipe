package org.cleanpipe.videopage.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import kotlinx.coroutines.delay

/** Snapshot state of a [Player], for the parts of the page that show playback. */
@Stable
internal class PlayerUiState {
    var isPlaying by mutableStateOf(false)
        internal set
    var playWhenReady by mutableStateOf(false)
        internal set
    var playbackState by mutableStateOf(Player.STATE_IDLE)
        internal set
    var positionMs by mutableLongStateOf(0L)
        internal set
    var durationMs by mutableLongStateOf(C.TIME_UNSET)
        internal set
    var bufferedMs by mutableLongStateOf(0L)
        internal set
    var cues by mutableStateOf<List<Cue>>(emptyList())
        internal set
    var hasRenderedFirstFrame by mutableStateOf(false)
        internal set
    var speed by mutableStateOf(1f)
        internal set
    var isLive by mutableStateOf(false)
        internal set

    val isBuffering get() = playbackState == Player.STATE_BUFFERING && playWhenReady
    val hasEnded get() = playbackState == Player.STATE_ENDED

    internal fun refresh(player: Player) {
        isPlaying = player.isPlaying
        playWhenReady = player.playWhenReady
        playbackState = player.playbackState
        positionMs = player.currentPosition
        durationMs = player.duration
        bufferedMs = player.bufferedPosition
        speed = player.playbackParameters.speed
        isLive = player.isCurrentMediaItemLive
    }
}

/** Observes [player] (which may be null while nothing has been prepared yet). */
@Composable
internal fun rememberPlayerUiState(player: Player?): PlayerUiState {
    val state = remember { PlayerUiState() }
    DisposableEffect(player) {
        if (player == null) {
            state.isPlaying = false
            state.playbackState = Player.STATE_IDLE
            state.hasRenderedFirstFrame = false
            return@DisposableEffect onDispose { }
        }
        state.refresh(player)
        state.cues = player.currentCues.cues
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                state.refresh(player)
            }

            override fun onCues(cueGroup: CueGroup) {
                state.cues = cueGroup.cues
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
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    // The position only needs ticking while it moves.
    LaunchedEffect(player, state.isPlaying) {
        while (player != null && state.isPlaying) {
            state.positionMs = player.currentPosition
            state.bufferedMs = player.bufferedPosition
            delay(250)
        }
    }
    return state
}
