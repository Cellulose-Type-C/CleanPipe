package org.schabi.newpipe.player

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.cleanpipe.ui.playmode.PlayModeChannel
import org.cleanpipe.ui.playmode.PlayModeQueueItem
import org.cleanpipe.ui.playmode.PlayModeRepeat
import org.cleanpipe.ui.playmode.PlayModeSuggestion
import org.cleanpipe.ui.playmode.PlayModeUiModel
import org.cleanpipe.videopage.VideoPagePlayback
import org.cleanpipe.videopage.VideoRequest
import org.schabi.newpipe.core.playback.Media3Playback
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.player.helper.PlayModeSessionStore
import org.schabi.newpipe.player.playqueue.PlayQueueItem
import org.schabi.newpipe.util.ExtractorHelper
import org.schabi.newpipe.util.awaitOnIo
import org.schabi.newpipe.util.image.ImageStrategy

/** Observes the shared Media3 player and drives the Compose Play Mode screen. */
class PlayModeViewModel(application: Application) : AndroidViewModel(application) {
    val model = PlayModeUiModel()

    private var player: Player? = null
    private var ticker: Job? = null
    private var detailsJob: Job? = null
    private var detailsUrl: String? = null
    private var restored = false
    private var started = false

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            updatePlayerState()
        }
    }

    fun start() {
        if (started) return
        started = true
        Media3Playback.startObserving()
        viewModelScope.launch {
            VideoPagePlayback.snapshot.collect { snapshot ->
                if (!restored) {
                    restored = true
                    restoreSavedSession()
                }
                model.queue = snapshot.items.map {
                    PlayModeQueueItem(it.url, it.title, it.uploader, it.thumbnailUrl, it.durationSeconds)
                }
                model.queueIndex = snapshot.index
                model.queueTitle = snapshot.queueTitle?.takeIf { it.isNotBlank() }
                    ?: snapshot.items.getOrNull(snapshot.index)?.title.orEmpty()
                model.hasItem = snapshot.items.isNotEmpty()
                model.shuffled = snapshot.shuffled
                model.repeatMode = when (snapshot.repeatMode) {
                    Player.REPEAT_MODE_ONE -> PlayModeRepeat.ONE
                    Player.REPEAT_MODE_ALL -> PlayModeRepeat.ALL
                    else -> PlayModeRepeat.OFF
                }
                val item = snapshot.items.getOrNull(snapshot.index)
                if (item != null) {
                    model.trackUrl = item.url
                    model.title = item.title
                    model.uploader = item.uploader
                    model.thumbnailUrl = item.thumbnailUrl
                    loadTrackDetails(item.serviceId, item.url, item.uploader)
                } else {
                    clearTrack()
                }
            }
        }
        viewModelScope.launch { VideoPagePlayback.player.collectLatest { attach(it) } }
    }

    private fun attach(active: Player?) {
        if (player !== active) {
            player?.removeListener(listener)
            player = active
            active?.addListener(listener)
            ticker?.cancel()
            ticker = active?.let {
                viewModelScope.launch {
                    while (isActive) {
                        model.positionMs = it.currentPosition.coerceAtLeast(0)
                        model.durationMs = it.duration.takeIf { duration -> duration != C.TIME_UNSET }
                            ?.coerceAtLeast(0) ?: 0
                        delay(250)
                    }
                }
            }
        }
        updatePlayerState()
    }

    private fun updatePlayerState() {
        val active = player
        model.playing = active?.isPlaying == true
        model.ended = active?.playbackState == Player.STATE_ENDED
        model.buffering = active?.playbackState == Player.STATE_BUFFERING
        model.playbackSpeed = active?.playbackParameters?.speed ?: 1f
    }

    private fun restoreSavedSession() {
        if (VideoPagePlayback.isInUse()) return
        if (Media3Playback.restoreSession(getApplication<Application>())) return
        restoreLegacySession()
    }

    /** One-time compatibility path for sessions written before the Media3 session store. */
    private fun restoreLegacySession() {
        val saved = PlayModeSessionStore.load(getApplication<Application>()) ?: return
        val requests = saved.streams.map { item ->
            VideoRequest(
                serviceId = item.serviceId,
                url = item.url,
                title = item.title,
                uploaderName = item.uploader,
                uploaderUrl = item.uploaderUrl,
                thumbnailUrl = ImageStrategy.choosePreferredImage(item.thumbnails),
                durationSeconds = item.duration
            )
        }
        if (requests.isEmpty()) return
        val index = saved.index.coerceIn(requests.indices)
        val position = saved.getItem(index)?.recoveryPosition ?: -1
        VideoPagePlayback.playQueue(
            getApplication<Application>(),
            requests,
            index,
            position.coerceAtLeast(0),
            false,
            saved.name
        )
    }

    private fun loadTrackDetails(serviceId: Int, url: String, uploader: String) {
        if (detailsUrl == url) return
        detailsUrl = url
        detailsJob?.cancel()
        model.channel = PlayModeChannel(
            serviceId = serviceId,
            url = "",
            name = uploader,
            avatarUrl = null,
            bannerUrl = null,
            subscriberCount = -1,
            description = "",
            verified = false
        )
        model.suggestions = emptyList()
        model.suggestionsLoading = true
        detailsJob = viewModelScope.launch {
            try {
                val info = ExtractorHelper.getStreamInfo(serviceId, url, false).awaitOnIo()
                if (detailsUrl != url) return@launch
                val channelUrl = info.subChannelUrl?.takeIf { it.isNotEmpty() }
                    ?: info.uploaderUrl.orEmpty()
                val channelName = info.subChannelName
                    ?.takeIf { it.isNotEmpty() && !info.subChannelUrl.isNullOrEmpty() }
                    ?: info.uploaderName.orEmpty()
                val channelAvatars = if (info.subChannelUrl.isNullOrEmpty()) {
                    info.uploaderAvatars.orEmpty()
                } else {
                    info.subChannelAvatars.orEmpty()
                }
                model.channel = PlayModeChannel(
                    serviceId = serviceId,
                    url = channelUrl,
                    name = channelName,
                    avatarUrl = ImageStrategy.choosePreferredImage(channelAvatars),
                    bannerUrl = null,
                    subscriberCount = info.uploaderSubscriberCount,
                    description = "",
                    verified = false
                )
                model.suggestions = info.relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .filter { it.url != url }
                    .distinctBy { it.url }
                    .take(4)
                    .map { stream ->
                        PlayModeSuggestion(
                            serviceId = stream.serviceId,
                            url = stream.url,
                            title = stream.name,
                            uploader = stream.uploaderName.orEmpty(),
                            uploaderUrl = stream.uploaderUrl,
                            thumbnailUrl = ImageStrategy.choosePreferredImage(stream.thumbnails),
                            durationSeconds = stream.duration
                        )
                    }
                model.suggestionsLoading = false

                if (channelUrl.isBlank()) return@launch
                val channelInfo = ExtractorHelper.getChannelInfo(serviceId, channelUrl, false).awaitOnIo()
                if (detailsUrl != url) return@launch
                model.channel = PlayModeChannel(
                    serviceId = serviceId,
                    url = channelInfo.url,
                    name = channelInfo.name.ifBlank { channelName },
                    avatarUrl = ImageStrategy.choosePreferredImage(channelInfo.avatars)
                        ?: ImageStrategy.choosePreferredImage(channelAvatars),
                    bannerUrl = ImageStrategy.choosePreferredImage(channelInfo.banners),
                    subscriberCount = channelInfo.subscriberCount.takeIf { it >= 0 }
                        ?: info.uploaderSubscriberCount,
                    description = channelInfo.description.orEmpty(),
                    verified = channelInfo.isVerified
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (detailsUrl == url) model.suggestionsLoading = false
                Log.w(TAG, "Could not load Play Mode channel details", error)
            }
        }
    }

    fun saveSession() {
        Media3Playback.saveSession(getApplication<Application>())
    }

    fun clearSession() {
        Media3Playback.clearSession(getApplication<Application>())
    }

    private fun clearTrack() {
        detailsJob?.cancel()
        detailsUrl = null
        model.trackUrl = null
        model.title = ""
        model.uploader = ""
        model.thumbnailUrl = null
        model.channel = null
        model.suggestions = emptyList()
        model.suggestionsLoading = false
        model.positionMs = 0
        model.durationMs = 0
        model.playing = false
    }

    fun currentItem(): PlayQueueItem? = Media3Playback.currentItem()?.let {
        val item = StreamInfoItem(it.serviceId, it.url, it.title, StreamType.VIDEO_STREAM)
        item.uploaderName = it.uploader
        item.uploaderUrl = it.uploaderUrl
        item.duration = it.durationSeconds
        item.thumbnails = ImageStrategy.dbUrlToImageList(it.thumbnailUrl)
        PlayQueueItem.fromPublicItem(item)
    }

    override fun onCleared() {
        saveSession()
        ticker?.cancel()
        detailsJob?.cancel()
        player?.removeListener(listener)
        player = null
        super.onCleared()
    }

    private companion object {
        const val TAG = "PlayModeViewModel"
    }
}
