package org.cleanpipe.videopage.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import org.cleanpipe.videopage.playback.PlaybackConsts
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.cleanpipe.videopage.playback.SubtitleParser
import org.cleanpipe.videopage.playback.VideoPlaybackSession
import org.cleanpipe.videopage.playback.VlcVideoPlaybackSession

@Composable
internal actual fun rememberPlayerUiState(player: VideoPlaybackSession?): PlayerUiState {
    val state = remember { PlayerUiState() }
    val vlc = player as? VlcVideoPlaybackSession
    val subtitles by PlaybackEngine.subtitleEntries.collectAsState()

    val version by (vlc?.stateVersion?.collectAsState() ?: remember { androidx.compose.runtime.mutableStateOf(0L) })
    val firstFrame by (vlc?.hasRenderedFirstFrame?.collectAsState() ?: remember { androidx.compose.runtime.mutableStateOf(false) })

    LaunchedEffect(player, version, firstFrame) {
        if (player == null) {
            state.isPlaying = false
            state.playWhenReady = false
            state.playbackState = PlaybackConsts.STATE_IDLE
            state.hasRenderedFirstFrame = false
            state.cues = emptyList()
        } else {
            state.refresh(player)
            state.hasRenderedFirstFrame = firstFrame
        }
    }

    LaunchedEffect(player, state.isPlaying, subtitles) {
        if (player == null) {
            state.cues = emptyList()
            return@LaunchedEffect
        }
        state.cues = SubtitleParser.cuesAt(subtitles, player.currentPosition)
        while (state.isPlaying) {
            val pos = player.currentPosition
            state.positionMs = pos
            state.bufferedMs = player.bufferedPosition
            state.cues = SubtitleParser.cuesAt(subtitles, pos)
            delay(200)
        }
    }

    return state
}
