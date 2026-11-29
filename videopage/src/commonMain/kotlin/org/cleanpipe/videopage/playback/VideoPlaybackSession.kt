package org.cleanpipe.videopage.playback

/**
 * Playback constants matching Media3 [androidx.media3.common.Player] and [androidx.media3.common.C]
 * so UI components stay platform-agnostic in commonMain.
 */
object PlaybackConsts {
    const val STATE_IDLE = 1
    const val STATE_BUFFERING = 2
    const val STATE_READY = 3
    const val STATE_ENDED = 4

    const val REPEAT_MODE_OFF = 0
    const val REPEAT_MODE_ONE = 1
    const val REPEAT_MODE_ALL = 2

    const val TIME_UNSET = Long.MIN_VALUE + 1L
}

/** Platform-agnostic control surface over the active media player (Media3 on Android, VLC on Desktop). */
interface VideoPlaybackSession {
    val isPlaying: Boolean
    val playWhenReady: Boolean
    val playbackState: Int
    val currentPosition: Long
    val duration: Long
    val bufferedPosition: Long
    val playbackSpeed: Float
    val isCurrentMediaItemLive: Boolean

    fun play()
    fun pause()
    fun stop()
    fun seekTo(positionMs: Long)
    fun seekBack()
    fun seekForward()
    fun seekToDefaultPosition()
}
