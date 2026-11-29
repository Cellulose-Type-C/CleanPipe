package org.cleanpipe.videopage.playback

import kotlinx.coroutines.flow.StateFlow
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.videopage.VideoRequest
import org.schabi.newpipe.extractor.stream.StreamInfo

internal data class NowPlaying(val request: VideoRequest, val plan: PlaybackPlan)
internal data class PlaybackFailure(val request: VideoRequest, val error: Throwable)

expect object PlaybackEngine {
    val player: StateFlow<VideoPlaybackSession?>
    internal val nowPlaying: StateFlow<NowPlaying?>
    internal val failure: StateFlow<PlaybackFailure?>
    val captionsEnabled: StateFlow<Boolean>

    fun currentRequest(): VideoRequest?
    fun currentStreamInfo(): StreamInfo?

    fun warmUp(context: PlatformContext)
    fun existingSession(): VideoPlaybackSession?

    val isInUse: Boolean
    fun isLive(): Boolean

    val hasSharedQueue: Boolean
    val shuffled: Boolean
    val repeatMode: Int

    fun play(
        context: PlatformContext,
        request: VideoRequest,
        info: StreamInfo,
        startPositionMs: Long,
        playWhenReady: Boolean,
        requestedQuality: String? = null,
        refreshingExpiredLinks: Boolean = false
    )

    fun changeQuality(context: PlatformContext, label: String?)
    fun setPlaybackSpeed(speed: Float)
    fun toggleShuffle()
    fun setShuffleEnabled(enabled: Boolean)
    fun skipToNext()
    fun skipToPrevious()
    fun cycleRepeat()
    fun setRepeatMode(mode: Int)
    fun setCaptionsEnabled(enabled: Boolean, context: PlatformContext)
    fun setVideoTrackEnabled(enabled: Boolean)
    fun release()
    fun clearFailure()
    fun setAudioOnly(audioOnly: Boolean)
    fun onOverlayVisibilityChanged(visible: Boolean)
    fun setQueue(requests: List<VideoRequest>)
    fun enqueue(request: VideoRequest): Boolean
    fun playIndex(index: Int)
    fun removeAt(index: Int)
}
