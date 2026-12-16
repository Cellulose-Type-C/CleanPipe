package org.cleanpipe.videopage.playback

import android.content.Context
import androidx.media3.common.Player
import kotlinx.coroutines.flow.StateFlow
import org.cleanpipe.videopage.VideoPagePlayback
import org.cleanpipe.videopage.VideoRequest
import org.cleanpipe.extractor.stream.StreamInfo

/** Queue and mode facade around the single Media3 engine. */
internal object SharedPlayback {
    val player: StateFlow<Player?> = PlaybackEngine.rawPlayer
    val publicSnapshot: StateFlow<VideoPagePlayback.Snapshot> = PlaybackEngine.publicSnapshot

    fun existingPlayer(): Player? = PlaybackEngine.existingPlayer()

    fun currentRequest(): VideoRequest? = PlaybackEngine.currentRequest()

    fun currentStreamInfo(): StreamInfo? = PlaybackEngine.currentStreamInfo()

    fun isInUse(): Boolean = PlaybackEngine.isInUse

    fun isLive(): Boolean = PlaybackEngine.isLive()

    fun playQueue(
        context: Context,
        requests: List<VideoRequest>,
        infos: List<StreamInfo>,
        startIndex: Int,
        audioMode: Boolean,
    ) {
        require(requests.size == infos.size && requests.isNotEmpty())
        PlaybackEngine.playSharedQueue(context, requests, infos, startIndex, audioMode)
    }

    fun enqueue(request: VideoRequest, info: StreamInfo): Boolean =
        PlaybackEngine.enqueueShared(request, info)

    fun enqueue(requests: List<VideoRequest>, next: Boolean = false): Boolean =
        PlaybackEngine.enqueueShared(requests, next)

    fun replaceUpcoming(requests: List<VideoRequest>, queueTitle: String? = null): Boolean =
        PlaybackEngine.replaceUpcomingShared(requests, queueTitle)

    fun playQueue(
        context: Context,
        requests: List<VideoRequest>,
        startIndex: Int,
        startPositionMs: Long,
        playWhenReady: Boolean,
        queueTitle: String?,
    ) {
        require(requests.isNotEmpty())
        PlaybackEngine.playSharedQueueLazy(
            context,
            requests,
            startIndex,
            startPositionMs,
            playWhenReady,
            queueTitle,
        )
    }

    fun playIndex(index: Int) {
        PlaybackEngine.playIndex(index)
    }

    fun skipToNext() {
        PlaybackEngine.skipToNext()
    }

    fun skipToPrevious() {
        PlaybackEngine.skipToPrevious()
    }

    fun removeAt(index: Int) {
        PlaybackEngine.removeAt(index)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        PlaybackEngine.moveQueueItem(fromIndex, toIndex)
    }

    fun setPlaybackSpeed(speed: Float) {
        PlaybackEngine.setPlaybackSpeed(speed)
    }

    fun setAudioOnly(audioOnly: Boolean) {
        PlaybackEngine.setAudioOnly(audioOnly)
    }

    fun toggleShuffle() {
        PlaybackEngine.toggleShuffle()
    }

    fun cycleRepeat() {
        PlaybackEngine.cycleRepeat()
    }

    fun setRepeatMode(mode: Int) {
        PlaybackEngine.setRepeatMode(mode)
    }

    fun setShuffleEnabled(enabled: Boolean) {
        PlaybackEngine.setShuffleEnabled(enabled)
    }

    fun release() {
        PlaybackEngine.release()
    }

}
