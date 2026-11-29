package org.cleanpipe.videopage.playback

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

internal class AndroidVideoPlaybackSession(val exoPlayer: ExoPlayer) : VideoPlaybackSession {
    override val isPlaying: Boolean get() = exoPlayer.isPlaying
    override val playWhenReady: Boolean get() = exoPlayer.playWhenReady
    override val playbackState: Int get() = exoPlayer.playbackState
    override val currentPosition: Long get() = exoPlayer.currentPosition
    override val duration: Long get() = exoPlayer.duration
    override val bufferedPosition: Long get() = exoPlayer.bufferedPosition
    override val playbackSpeed: Float get() = exoPlayer.playbackParameters.speed
    override val isCurrentMediaItemLive: Boolean get() = exoPlayer.isCurrentMediaItemLive

    override fun play() = exoPlayer.play()
    override fun pause() = exoPlayer.pause()
    override fun stop() = exoPlayer.stop()
    override fun seekTo(positionMs: Long) = exoPlayer.seekTo(positionMs)
    override fun seekBack() = exoPlayer.seekBack()
    override fun seekForward() = exoPlayer.seekForward()
    override fun seekToDefaultPosition() = exoPlayer.seekToDefaultPosition()
}
