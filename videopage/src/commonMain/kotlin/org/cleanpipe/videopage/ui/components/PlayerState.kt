package org.cleanpipe.videopage.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.cleanpipe.videopage.playback.PlaybackConsts
import org.cleanpipe.videopage.playback.VideoPlaybackSession

/** Snapshot state of a [VideoPlaybackSession], for the parts of the page that show playback. */
@Stable
internal class PlayerUiState {
    var isPlaying by mutableStateOf(false)
        internal set
    var playWhenReady by mutableStateOf(false)
        internal set
    var playbackState by mutableStateOf(PlaybackConsts.STATE_IDLE)
        internal set
    var positionMs by mutableLongStateOf(0L)
        internal set
    var durationMs by mutableLongStateOf(PlaybackConsts.TIME_UNSET)
        internal set
    var bufferedMs by mutableLongStateOf(0L)
        internal set
    var cues by mutableStateOf<List<String>>(emptyList())
        internal set
    var hasRenderedFirstFrame by mutableStateOf(false)
        internal set
    var speed by mutableStateOf(1f)
        internal set
    var isLive by mutableStateOf(false)
        internal set

    val isBuffering get() = playbackState == PlaybackConsts.STATE_BUFFERING && playWhenReady
    val hasEnded get() = playbackState == PlaybackConsts.STATE_ENDED

    internal fun refresh(player: VideoPlaybackSession) {
        if (isPlaying != player.isPlaying) isPlaying = player.isPlaying
        if (playWhenReady != player.playWhenReady) playWhenReady = player.playWhenReady
        if (playbackState != player.playbackState) playbackState = player.playbackState
        if (durationMs != player.duration) durationMs = player.duration
        if (speed != player.playbackSpeed) speed = player.playbackSpeed
        if (isLive != player.isCurrentMediaItemLive) isLive = player.isCurrentMediaItemLive
        if (!player.isPlaying) {
            if (positionMs != player.currentPosition) positionMs = player.currentPosition
            if (bufferedMs != player.bufferedPosition) bufferedMs = player.bufferedPosition
        }
    }
}

/** Observes [player] (which may be null while nothing has been prepared yet). */
@Composable
internal expect fun rememberPlayerUiState(player: VideoPlaybackSession?): PlayerUiState
