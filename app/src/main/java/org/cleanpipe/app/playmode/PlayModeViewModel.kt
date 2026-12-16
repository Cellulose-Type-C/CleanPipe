package org.cleanpipe.app.playmode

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
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.cleanpipe.app.core.playback.Media3Playback
import org.cleanpipe.app.core.playback.queue.PlayQueueItem
import org.cleanpipe.app.playmode.PlayModeSessionStore
import org.cleanpipe.app.util.ExtractorHelper
import org.cleanpipe.app.util.image.ImageStrategy
import org.cleanpipe.extractor.stream.StreamInfoItem
import org.cleanpipe.extractor.stream.StreamType
import org.cleanpipe.ui.playmode.PlayModeChannel
import org.cleanpipe.ui.playmode.PlayModeJamHealthStatus
import org.cleanpipe.ui.playmode.PlayModeJamParticipant
import org.cleanpipe.ui.playmode.PlayModeQueueItem
import org.cleanpipe.ui.playmode.PlayModeRadioTrack
import org.cleanpipe.ui.playmode.PlayModeRepeat
import org.cleanpipe.ui.playmode.PlayModeSuggestion
import org.cleanpipe.ui.playmode.PlayModeUiModel
import org.cleanpipe.videopage.VideoPagePlayback
import org.cleanpipe.videopage.VideoRequest

/** Observes the shared Media3 player and drives the Compose Play Mode screen. */
class PlayModeViewModel(application: Application) : AndroidViewModel(application) {
    val model = PlayModeUiModel()

    private var player: Player? = null
    private var ticker: Job? = null
    private var detailsJob: Job? = null
    private var detailsUrl: String? = null
    internal var lastObservedTrackUrl: String? = null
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
        PlayModeRadioEngine.ensureObserving()
        PlayModeJamEngine.initialize(getApplication())
        viewModelScope.launch {
            PlayModeJamEngine.state.collect { jam ->
                model.jamActive = jam.active
                model.jamConnecting = jam.connecting
                model.jamReconnecting = jam.reconnecting
                model.jamRoomCode = jam.roomCode
                model.jamServerUrl = jam.serverUrl
                model.jamServerHost = jam.serverHost
                model.jamDefaultServerUrl = jam.defaultServerUrl
                model.jamDisplayName = jam.displayName
                model.jamLastRoomCode = jam.lastRoomCode
                model.jamIsHost = jam.isHost
                model.jamGuestsCanControl = jam.guestsCanControl
                model.jamPasswordProtected = jam.passwordProtected
                model.jamInviteLink = jam.inviteLink
                model.jamError = jam.errorMessage
                model.jamErrorCode = jam.errorCode
                model.jamReconnectCountdownSec = jam.reconnectCountdownSec
                model.jamReconnectAttempt = jam.reconnectAttempt
                model.jamMaxReconnectAttempts = jam.maxReconnectAttempts
                model.jamSyncRttMs = jam.syncRttMs
                model.jamSyncOffsetMs = jam.syncOffsetMs
                model.jamLastSyncAtMs = jam.lastSyncAtMs
                model.jamServerVersion = jam.serverVersion
                model.jamProtocolVersion = jam.protocolVersion
                model.jamHealthStatus = when (jam.healthCheck.status) {
                    PlayModeJamEngine.HealthStatus.IDLE -> PlayModeJamHealthStatus.IDLE
                    PlayModeJamEngine.HealthStatus.CHECKING -> PlayModeJamHealthStatus.CHECKING
                    PlayModeJamEngine.HealthStatus.REACHABLE -> PlayModeJamHealthStatus.REACHABLE
                    PlayModeJamEngine.HealthStatus.FAILED -> PlayModeJamHealthStatus.FAILED
                }
                model.jamHealthMessage = jam.healthCheck.message
                model.jamHealthExtractedCode = jam.healthCheck.extractedRoomCode
                model.jamHealthNormalizedUrl = jam.healthCheck.normalizedUrl
                model.jamParticipants = jam.participants.map { member ->
                    PlayModeJamParticipant(
                        id = member.id,
                        name = member.name,
                        isHost = member.isHost,
                        isSelf = member.isSelf
                    )
                }
                if (model.queue.isNotEmpty()) {
                    val provenance = jam.trackAddedBy
                    val updated = model.queue.map { row ->
                        val owner = if (jam.active) provenance[row.url] else null
                        if (row.addedBy == owner) row else row.copy(addedBy = owner)
                    }
                    if (updated != model.queue) {
                        model.queue = updated
                    }
                }
            }
        }
        viewModelScope.launch {
            PlayModeRadioEngine.state.collect { radio ->
                model.radioActive = radio.active
                model.radioLoading = radio.loading
                model.radioLoadingMore = radio.loadingMore
                model.radioIsArtist = radio.mode == PlayModeRadioEngine.Mode.ARTIST
                model.radioStationName = radio.stationName
                model.radioSeedTitle = radio.seedTitle
                model.radioSeedUploader = radio.seedUploader
                model.radioCoverUrl = radio.coverUrl
                model.radioSavedPlaylist = radio.savedPlaylist
                model.radioTracks = radio.tracks.map { track ->
                    PlayModeRadioTrack(
                        serviceId = track.serviceId,
                        url = track.url,
                        title = track.title.orEmpty(),
                        uploader = track.uploaderName.orEmpty(),
                        uploaderUrl = track.uploaderUrl,
                        thumbnailUrl = track.thumbnailUrl,
                        durationSeconds = track.durationSeconds
                    )
                }
            }
        }
        viewModelScope.launch {
            VideoPagePlayback.snapshot.collect { snapshot ->
                if (!restored) {
                    restored = true
                    restoreSavedSession()
                    // Restoring publishes a fresh snapshot; do not apply the stale one that was
                    // captured before the restore and would clear the newly restored queue.
                    // When nothing could be restored, ignore only this initial empty snapshot.
                    if (snapshot.items.isEmpty()) return@collect
                }
                val jamState = PlayModeJamEngine.state.value
                model.queue = snapshot.items.map {
                    PlayModeQueueItem(
                        url = it.url,
                        title = it.title,
                        uploader = it.uploader,
                        thumbnailUrl = it.thumbnailUrl,
                        durationSeconds = it.durationSeconds,
                        addedBy = if (jamState.active) jamState.trackAddedBy[it.url] else null
                    )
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
                        val fallbackMs = (model.queue.getOrNull(model.queueIndex)?.durationSeconds ?: 0L)
                            .coerceAtLeast(0L) * 1000L
                        model.durationMs = it.duration.takeIf { duration -> duration != C.TIME_UNSET && duration > 0L }
                            ?: fallbackMs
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
                val info = ExtractorHelper.getStreamInfo(serviceId, url, false)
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
                val channelInfo = ExtractorHelper.getChannelInfo(serviceId, channelUrl, false)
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

    fun currentItem(): PlayQueueItem? {
        val item = Media3Playback.currentItem() ?: return null
        val info = VideoPagePlayback.currentStreamInfo()
        // Keep the real stream type (music/shorts/audio) when saving the current track to a
        // playlist; the loaded extractor info is authoritative, the preview item is a fallback.
        if (info != null && info.url == item.url && info.serviceId == item.serviceId) {
            return PlayQueueItem(info)
        }
        val preview = StreamInfoItem(item.serviceId, item.url, item.title, StreamType.VIDEO_STREAM)
        preview.uploaderName = item.uploader
        preview.uploaderUrl = item.uploaderUrl
        preview.duration = item.durationSeconds
        preview.thumbnails = ImageStrategy.dbUrlToImageList(item.thumbnailUrl)
        return PlayQueueItem.fromPublicItem(preview)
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
