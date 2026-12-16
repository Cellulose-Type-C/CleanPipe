package org.cleanpipe.videopage

import android.content.Context
import androidx.media3.common.Player
import kotlinx.coroutines.flow.StateFlow
import org.cleanpipe.videopage.playback.SharedPlayback
import org.cleanpipe.extractor.stream.StreamInfo

/** Small public API so the app shell and audio UI can share the Media3 playback core. */
object VideoPagePlayback {
    data class QueueItem(
        val serviceId: Int,
        val url: String,
        val title: String,
        val uploader: String,
        val thumbnailUrl: String?,
        val durationSeconds: Long,
        val uploaderUrl: String? = null,
        val uploaderAvatarUrl: String? = null,
    )

    data class Snapshot(
        val items: List<QueueItem> = emptyList(),
        val index: Int = 0,
        val audioMode: Boolean = false,
        val queueTitle: String? = null,
        val shuffled: Boolean = false,
        val repeatMode: Int = Player.REPEAT_MODE_OFF,
    )

    val player: StateFlow<Player?> = SharedPlayback.player
    val snapshot: StateFlow<Snapshot> = SharedPlayback.publicSnapshot

    fun existingPlayer(): Player? = SharedPlayback.existingPlayer()

    fun currentRequest(): VideoRequest? = SharedPlayback.currentRequest()

    /** Full extractor data for the loaded track, including its real stream type. */
    fun currentStreamInfo(): StreamInfo? = SharedPlayback.currentStreamInfo()

    fun isInUse(): Boolean = SharedPlayback.isInUse()

    fun isLive(): Boolean = SharedPlayback.isLive()

    fun playQueue(
        context: Context,
        requests: List<VideoRequest>,
        infos: List<StreamInfo>,
        startIndex: Int,
        audioMode: Boolean,
    ) {
        SharedPlayback.playQueue(context, requests, infos, startIndex, audioMode)
    }

    fun enqueue(request: VideoRequest, info: StreamInfo): Boolean =
        SharedPlayback.enqueue(request, info)

    @JvmStatic
    fun enqueue(requests: List<VideoRequest>): Boolean = SharedPlayback.enqueue(requests)

    @JvmStatic
    fun enqueueNext(requests: List<VideoRequest>): Boolean = SharedPlayback.enqueue(requests, true)

    @JvmStatic
    fun replaceUpcoming(requests: List<VideoRequest>, queueTitle: String? = null): Boolean =
        SharedPlayback.replaceUpcoming(requests, queueTitle)

    fun playQueue(
        context: Context,
        requests: List<VideoRequest>,
        startIndex: Int,
        startPositionMs: Long,
        playWhenReady: Boolean,
        queueTitle: String?,
    ) {
        SharedPlayback.playQueue(
            context,
            requests,
            startIndex,
            startPositionMs,
            playWhenReady,
            queueTitle,
        )
    }

    fun playIndex(index: Int) {
        SharedPlayback.playIndex(index)
    }

    fun skipToNext() {
        SharedPlayback.skipToNext()
    }

    fun skipToPrevious() {
        SharedPlayback.skipToPrevious()
    }

    fun removeAt(index: Int) {
        SharedPlayback.removeAt(index)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        SharedPlayback.moveQueueItem(fromIndex, toIndex)
    }

    fun setPlaybackSpeed(speed: Float) {
        SharedPlayback.setPlaybackSpeed(speed)
    }

    fun setAudioOnly(audioOnly: Boolean) {
        SharedPlayback.setAudioOnly(audioOnly)
    }

    fun toggleShuffle() = SharedPlayback.toggleShuffle()

    fun cycleRepeat() = SharedPlayback.cycleRepeat()

    fun setRepeatMode(mode: Int) {
        SharedPlayback.setRepeatMode(mode)
    }

    fun setShuffleEnabled(enabled: Boolean) = SharedPlayback.setShuffleEnabled(enabled)

    fun release() {
        SharedPlayback.release()
    }
}
