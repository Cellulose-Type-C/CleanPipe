package org.cleanpipe.app.core.playback

import android.content.Context
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.ui.playmode.PlayModeQueueItem
import org.cleanpipe.ui.playmode.PlayModeRepeat
import org.cleanpipe.videopage.VideoPagePlayback
import org.cleanpipe.videopage.VideoRequest
import org.cleanpipe.videopage.data.Images

/** Public, app-safe bridge to the Media3 engine owned by the video-page module. */
object Media3Playback {
    data class QueueItem(
        val serviceId: Int,
        val url: String,
        val title: String,
        val uploader: String,
        val thumbnailUrl: String?,
        val durationSeconds: Long,
        val uploaderUrl: String? = null,
        val uploaderAvatarUrl: String? = null
    )

    data class State(
        val items: List<QueueItem> = emptyList(),
        val index: Int = 0,
        val playing: Boolean = false,
        val playbackState: Int = Player.STATE_IDLE,
        val starting: Boolean = false,
        val shuffled: Boolean = false,
        val repeat: PlayModeRepeat = PlayModeRepeat.OFF,
        val audioMode: Boolean = false,
        val videoWidth: Int = 0,
        val videoHeight: Int = 0
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var observer: CoroutineScope? = null
    private var playerListener: Player.Listener? = null
    private var previousPlayer: Player? = null

    @Synchronized
    fun startObserving() {
        if (observer != null) return
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        observer = scope
        scope.launch {
            VideoPagePlayback.player.collect { player ->
                playerListener?.let { old -> previousPlayer?.removeListener(old) }
                previousPlayer = player
                if (player == null) {
                    _state.value = State()
                } else {
                    val listener = object : Player.Listener {
                        override fun onEvents(player: Player, events: Player.Events) {
                            updateFromEngine()
                        }
                    }
                    player.addListener(listener)
                    playerListener = listener
                    updateFromEngine()
                }
            }
        }
        scope.launch {
            VideoPagePlayback.snapshot.collect { updateFromEngine() }
        }
    }

    private fun updateFromEngine() {
        val snapshot = VideoPagePlayback.snapshot.value
        val player = VideoPagePlayback.existingPlayer()
        val loadingItem = snapshot.items.getOrNull(snapshot.index)?.url != VideoPagePlayback.currentRequest()?.url
        _state.value = State(
            items = snapshot.items.map {
                QueueItem(
                    it.serviceId,
                    it.url,
                    it.title,
                    it.uploader,
                    it.thumbnailUrl,
                    it.durationSeconds,
                    it.uploaderUrl,
                    it.uploaderAvatarUrl
                )
            },
            index = snapshot.index,
            playing = player?.isPlaying == true,
            playbackState = player?.playbackState ?: Player.STATE_IDLE,
            videoWidth = player?.videoSize?.width?.takeIf { it > 0 } ?: 0,
            videoHeight = player?.videoSize?.height?.takeIf { it > 0 } ?: 0,
            starting = snapshot.audioMode && snapshot.items.isNotEmpty() && (player == null || loadingItem),
            shuffled = snapshot.shuffled,
            repeat = when (snapshot.repeatMode) {
                Player.REPEAT_MODE_ONE -> PlayModeRepeat.ONE
                Player.REPEAT_MODE_ALL -> PlayModeRepeat.ALL
                else -> PlayModeRepeat.OFF
            },
            audioMode = snapshot.audioMode
        )
    }

    fun currentItem(): QueueItem? = state.value.items.getOrNull(state.value.index)

    fun currentPosition(): Long = VideoPagePlayback.existingPlayer()?.currentPosition ?: -1

    fun currentDuration(): Long = VideoPagePlayback.existingPlayer()?.duration?.takeIf { it > 0 }
        ?: currentItem()?.durationSeconds?.times(1000) ?: 0

    fun playAudio(context: Context, info: StreamInfo) {
        VideoPagePlaybackContract(context).playAudio(info)
    }

    fun playAudio(context: Context, infos: List<StreamInfo>, startIndex: Int = 0) {
        VideoPagePlaybackContract(context).playAudio(infos, startIndex)
    }

    fun enqueue(info: StreamInfo): Boolean {
        val request = VideoRequest(
            serviceId = info.serviceId,
            url = info.url,
            title = info.name,
            uploaderName = info.uploaderName,
            uploaderUrl = info.uploaderUrl,
            uploaderAvatarUrl = Images.small(info.uploaderAvatars),
            thumbnailUrl = Images.best(info.thumbnails),
            durationSeconds = info.duration
        )
        return VideoPagePlayback.enqueue(request, info)
    }

    /** Starts a queue from preview metadata; each stream is fetched when it is selected. */
    fun playQueue(
        context: Context,
        requests: List<VideoRequest>,
        startIndex: Int,
        startPositionMs: Long,
        playWhenReady: Boolean,
        queueTitle: String? = null
    ) {
        if (requests.isEmpty()) return
        VideoPagePlayback.playQueue(
            context.applicationContext,
            requests,
            startIndex,
            startPositionMs,
            playWhenReady,
            queueTitle
        )
        startObserving()
    }

    fun enqueue(requests: List<VideoRequest>, next: Boolean): Boolean {
        if (requests.isEmpty()) return false
        return if (next) {
            VideoPagePlayback.enqueueNext(requests)
        } else {
            VideoPagePlayback.enqueue(requests)
        }
    }

    fun replaceUpcoming(requests: List<VideoRequest>, queueTitle: String? = null): Boolean = VideoPagePlayback.replaceUpcoming(requests, queueTitle)

    fun isAudioActive(): Boolean {
        val snapshot = VideoPagePlayback.snapshot.value
        return snapshot.audioMode && snapshot.items.isNotEmpty()
    }

    /** True only while Play Mode is actively playing or preparing, not when paused. */
    fun isAudioActivelyPlaying(): Boolean {
        if (!isAudioActive()) return false
        val player = VideoPagePlayback.existingPlayer()
        return player?.playWhenReady == true || player?.isPlaying == true || _state.value.starting
    }

    fun togglePlayPause() {
        VideoPagePlayback.existingPlayer()?.let {
            when (it.playbackState) {
                Player.STATE_ENDED -> {
                    it.seekTo(0)
                    it.play()
                }

                Player.STATE_IDLE -> {
                    val snapshot = VideoPagePlayback.snapshot.value
                    if (snapshot.items.isNotEmpty()) {
                        VideoPagePlayback.playIndex(snapshot.index)
                    } else {
                        it.prepare()
                        it.play()
                    }
                }

                else -> it.playWhenReady = !it.playWhenReady
            }
        } ?: run {
            val snapshot = VideoPagePlayback.snapshot.value
            if (snapshot.audioMode && snapshot.items.isNotEmpty()) {
                VideoPagePlayback.playIndex(snapshot.index)
            }
        }
    }

    fun select(index: Int) {
        VideoPagePlayback.playIndex(index)
    }

    fun skipNext() {
        VideoPagePlayback.skipToNext()
    }

    fun skipPrevious() {
        VideoPagePlayback.skipToPrevious()
    }

    fun remove(index: Int) {
        VideoPagePlayback.removeAt(index)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        VideoPagePlayback.moveQueueItem(fromIndex, toIndex)
    }

    fun toggleShuffle() {
        VideoPagePlayback.toggleShuffle()
        updateFromEngine()
    }

    fun cycleRepeat() {
        VideoPagePlayback.cycleRepeat()
        updateFromEngine()
    }

    fun setSpeed(speed: Float) {
        VideoPagePlayback.setPlaybackSpeed(speed)
    }

    /** Persists only queue metadata and the resume point. Media links are never stored. */
    fun saveSession(context: Context) {
        val snapshot = VideoPagePlayback.snapshot.value
        if (snapshot.items.isEmpty()) {
            if (!VideoPagePlayback.isInUse()) Media3SessionStore.clear(context)
            return
        }
        // A queue that the video page owns is not the Play Mode session.
        if (!snapshot.audioMode) return
        val player = VideoPagePlayback.existingPlayer()
        val position = if (VideoPagePlayback.isLive() || player == null ||
            player.playbackState == Player.STATE_IDLE
        ) {
            -1
        } else {
            player.currentPosition
        }
        Media3SessionStore.save(
            context,
            Media3SessionStore.Session(
                items = snapshot.items.map {
                    Media3SessionStore.Item(
                        serviceId = it.serviceId,
                        url = it.url,
                        title = it.title,
                        uploader = it.uploader,
                        thumbnailUrl = it.thumbnailUrl,
                        durationSeconds = it.durationSeconds
                    )
                },
                index = snapshot.index,
                positionMs = position,
                queueTitle = snapshot.queueTitle
            )
        )
    }

    /** Restores a saved audio queue without fetching every video up front. */
    fun restoreSession(context: Context): Boolean {
        if (VideoPagePlayback.snapshot.value.items.isNotEmpty() || VideoPagePlayback.isInUse()) {
            return false
        }
        val saved = Media3SessionStore.load(context) ?: return false
        val requests = saved.items.map { item ->
            VideoRequest(
                serviceId = item.serviceId,
                url = item.url,
                title = item.title,
                uploaderName = item.uploader,
                thumbnailUrl = item.thumbnailUrl,
                durationSeconds = item.durationSeconds
            )
        }
        playQueue(
            context,
            requests,
            saved.index,
            saved.positionMs.coerceAtLeast(0),
            playWhenReady = false,
            queueTitle = saved.queueTitle
        )
        return true
    }

    fun clearSession(context: Context) {
        Media3SessionStore.clear(context)
    }
}

/** Java callers use this activity-neutral facade. */
class VideoPagePlaybackContract(private val context: Context) {
    fun playAudio(info: StreamInfo) = playAudio(listOf(info), 0)

    fun playAudio(infos: List<StreamInfo>, startIndex: Int) {
        require(infos.isNotEmpty()) { "A playback queue cannot be empty" }
        val requests = infos.map { info ->
            VideoRequest(
                serviceId = info.serviceId,
                url = info.url,
                title = info.name,
                uploaderName = info.uploaderName,
                uploaderUrl = info.uploaderUrl,
                uploaderAvatarUrl = Images.small(info.uploaderAvatars),
                thumbnailUrl = Images.best(info.thumbnails),
                durationSeconds = info.duration
            )
        }
        VideoPagePlayback.playQueue(
            context.applicationContext,
            requests,
            infos,
            startIndex.coerceIn(0, requests.lastIndex),
            true
        )
        Media3Playback.startObserving()
    }
}
