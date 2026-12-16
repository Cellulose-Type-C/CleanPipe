package org.cleanpipe.videopage.playback

import kotlinx.coroutines.flow.StateFlow
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.videopage.VideoRequest
import org.cleanpipe.extractor.stream.StreamInfo

internal data class NowPlaying(val request: VideoRequest, val plan: PlaybackPlan)
internal data class PlaybackFailure(val request: VideoRequest, val error: Throwable)

enum class SleepTimerOption(val durationMs: Long?) {
    OFF(null),
    MINUTES_10(10 * 60_000L),
    MINUTES_15(15 * 60_000L),
    MINUTES_20(20 * 60_000L),
    MINUTES_30(30 * 60_000L),
    MINUTES_45(45 * 60_000L),
    MINUTES_60(60 * 60_000L),
    END_OF_VIDEO(-1L)
}

data class SleepTimerState(
    val option: SleepTimerOption = SleepTimerOption.OFF,
    val endTimeMs: Long? = null
)

expect object PlaybackEngine {
    val player: StateFlow<VideoPlaybackSession?>
    internal val nowPlaying: StateFlow<NowPlaying?>
    internal val failure: StateFlow<PlaybackFailure?>
    val captionsEnabled: StateFlow<Boolean>
    val repeatModeFlow: StateFlow<Int>
    val stableVolumeEnabled: StateFlow<Boolean>
    val sleepTimerState: StateFlow<SleepTimerState>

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
        refreshingExpiredLinks: Boolean = false,
        requestedAudioTrackId: String? = null
    )

    fun changeQuality(context: PlatformContext, label: String?)
    fun changeAudioTrack(context: PlatformContext, trackId: String?)
    fun setPlaybackSpeed(speed: Float)
    fun toggleShuffle()
    fun setShuffleEnabled(enabled: Boolean)
    fun skipToNext()
    fun skipToPrevious()
    fun cycleRepeat()
    fun setRepeatMode(mode: Int)
    fun setCaptionsEnabled(enabled: Boolean, context: PlatformContext)
    fun setStableVolumeEnabled(enabled: Boolean)
    fun setSleepTimer(option: SleepTimerOption)
    fun remainingSleepMinutes(): Int?
    fun setVideoTrackEnabled(enabled: Boolean)
    fun release()
    fun clearFailure()
    fun setAudioOnly(audioOnly: Boolean)
    fun onOverlayVisibilityChanged(visible: Boolean)
    fun setQueue(requests: List<VideoRequest>)
    fun enqueue(request: VideoRequest): Boolean
    fun playIndex(index: Int)
    fun removeAt(index: Int)
    fun moveQueueItem(fromIndex: Int, toIndex: Int)
}
