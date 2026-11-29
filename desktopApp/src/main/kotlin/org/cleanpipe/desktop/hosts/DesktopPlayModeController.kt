package org.cleanpipe.desktop.hosts

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.desktop.data.DesktopMetadataCache
import org.cleanpipe.desktop.data.toVideoItem
import org.cleanpipe.desktop.data.toVideoRequest
import org.cleanpipe.desktop.ui.DesktopNavigator
import org.cleanpipe.desktop.ui.DesktopRoute
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.platform.copyToClipboard
import org.cleanpipe.ui.platform.shareText
import org.cleanpipe.ui.platform.showToast
import org.cleanpipe.ui.playmode.PlayModeActions
import org.cleanpipe.ui.playmode.PlayModeChannel
import org.cleanpipe.ui.playmode.PlayModeLyricsStatus
import org.cleanpipe.ui.playmode.PlayModePlaylist
import org.cleanpipe.ui.playmode.PlayModeQueueItem
import org.cleanpipe.ui.playmode.PlayModeRepeat
import org.cleanpipe.ui.playmode.PlayModeSuggestion
import org.cleanpipe.ui.playmode.PlayModeUiModel
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.VideoRequest
import org.cleanpipe.videopage.data.Images
import org.cleanpipe.videopage.playback.PlaybackConsts
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

internal class DesktopPlayModeController(
    private val context: PlatformContext,
    private val db: DesktopDatabase,
    private val metadata: DesktopMetadataCache,
    private val navigator: DesktopNavigator
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var detailsUrl: String? = null
    private var detailsLoaded = false
    private var lovedUrl: String? = null
    private var lovedJob: Job? = null
    val model = PlayModeUiModel()

    init {
        scope.launch {
            while (true) {
                syncFromEngine()
                delay(250L)
            }
        }
    }

    fun playSingle(context: PlatformContext, video: VideoItem) {
        VideoPage.onOtherPlaybackStarted()
        scope.launch {
            runCatching { metadata.getStreamInfo(video.serviceId, video.url) }
                .onSuccess { info ->
                    PlaybackEngine.playSharedQueue(
                        context = context,
                        requests = listOf(video.toVideoRequest()),
                        infos = listOf(info),
                        startIndex = 0,
                        audio = true
                    )
                }
                .onFailure {
                    showToast(context, it.message ?: "Could not start audio playback")
                }
        }
    }

    fun playFromInfo(context: PlatformContext, info: StreamInfo) {
        VideoPage.onOtherPlaybackStarted()
        val req = info.toVideoItem().toVideoRequest()
        PlaybackEngine.playSharedQueue(
            context = context,
            requests = listOf(req),
            infos = listOf(info),
            startIndex = 0,
            audio = true
        )
    }

    fun playList(context: PlatformContext, videos: List<VideoItem>, startIndex: Int, queueTitle: String? = null) {
        playQueue(videos, startIndex, queueTitle)
    }

    fun playQueue(videos: List<VideoItem>, startIndex: Int = 0, queueTitle: String? = null) {
        if (videos.isEmpty()) return
        val idx = startIndex.coerceIn(videos.indices)
        val first = videos[idx]
        VideoPage.onOtherPlaybackStarted()
        scope.launch {
            runCatching { metadata.getStreamInfo(first.serviceId, first.url) }
                .onSuccess { info ->
                    PlaybackEngine.playSharedQueue(
                        context = context,
                        requests = videos.map(VideoItem::toVideoRequest),
                        startIndex = idx,
                        audio = true,
                        queueTitle = queueTitle,
                        preloadedInfos = mapOf(first.url to info)
                    )
                }
                .onFailure {
                    showToast(context, it.message ?: "Could not start audio playback")
                }
        }
    }

    private fun syncFromEngine() {
        val snap = PlaybackEngine.queueSnapshot.value
        val reqNow = PlaybackEngine.currentRequest()
        val infoNow = PlaybackEngine.currentStreamInfo()
        val session = PlaybackEngine.existingSession()
        if (!snap.audioMode || reqNow == null) {
            detailsUrl = null
            detailsLoaded = false
            lovedUrl = null
            lovedJob?.cancel()
            model.loved = false
            model.channel = null
            model.suggestions = emptyList()
            model.suggestionsLoading = false
            model.hasItem = false
            return
        }
        model.hasItem = true
        model.trackUrl = reqNow.url
        model.title = infoNow?.name?.ifBlank { reqNow.title.orEmpty() } ?: reqNow.title.orEmpty()
        model.uploader = infoNow?.uploaderName?.ifBlank { reqNow.uploaderName.orEmpty() } ?: reqNow.uploaderName.orEmpty()
        model.queueTitle = snap.queueTitle.orEmpty()
        model.thumbnailUrl = reqNow.thumbnailUrl
        if (lovedUrl != reqNow.url) {
            lovedUrl = reqNow.url
            lovedJob?.cancel()
            model.loved = false
            lovedJob = scope.launch {
                db.observeIsLoved(reqNow.url).collect { loved -> model.loved = loved }
            }
        }
        if (detailsUrl != reqNow.url || (infoNow != null && !detailsLoaded)) {
            detailsUrl = reqNow.url
            detailsLoaded = infoNow != null
            val channelUrl = infoNow?.subChannelUrl?.takeIf { it.isNotEmpty() }
                ?: infoNow?.uploaderUrl?.takeIf { it.isNotEmpty() }
                ?: reqNow.uploaderUrl.orEmpty()
            val channelName = infoNow?.subChannelName
                ?.takeIf { it.isNotEmpty() && !infoNow?.subChannelUrl.isNullOrEmpty() }
                ?: infoNow?.uploaderName?.takeIf { it.isNotEmpty() }
                ?: reqNow.uploaderName.orEmpty()
            val channelAvatars = if (infoNow?.subChannelUrl.isNullOrEmpty()) {
                infoNow?.uploaderAvatars
            } else {
                infoNow?.subChannelAvatars
            }
            model.channel = PlayModeChannel(
                serviceId = reqNow.serviceId,
                url = channelUrl,
                name = channelName,
                avatarUrl = Images.small(channelAvatars) ?: reqNow.uploaderAvatarUrl,
                bannerUrl = null,
                subscriberCount = infoNow?.uploaderSubscriberCount ?: -1,
                description = "",
                verified = false
            )
            model.suggestions = infoNow?.relatedItems
                ?.filterIsInstance<StreamInfoItem>()
                ?.filter { it.url != reqNow.url }
                ?.distinctBy { it.url }
                ?.take(4)
                ?.map { stream ->
                    PlayModeSuggestion(
                        serviceId = stream.serviceId,
                        url = stream.url,
                        title = stream.name,
                        uploader = stream.uploaderName.orEmpty(),
                        uploaderUrl = stream.uploaderUrl,
                        thumbnailUrl = Images.best(stream.thumbnails),
                        durationSeconds = stream.duration
                    )
                }
                .orEmpty()
            model.suggestionsLoading = false
        }
        model.playing = session?.isPlaying == true
        model.ended = session?.playbackState == PlaybackConsts.STATE_ENDED
        model.buffering = session?.playbackState == PlaybackConsts.STATE_BUFFERING && session.playWhenReady
        model.positionMs = session?.currentPosition ?: 0L
        model.durationMs = (session?.duration ?: 0L).coerceAtLeast(0L)
        model.shuffled = snap.shuffled
        model.repeatMode = when (snap.repeatMode) {
            PlaybackConsts.REPEAT_MODE_ONE -> PlayModeRepeat.ONE
            PlaybackConsts.REPEAT_MODE_ALL -> PlayModeRepeat.ALL
            else -> PlayModeRepeat.OFF
        }
        model.playbackSpeed = session?.playbackSpeed ?: 1f
        model.queue = snap.items.map { req ->
            PlayModeQueueItem(
                url = req.url,
                title = req.title.orEmpty(),
                uploader = req.uploaderName.orEmpty(),
                thumbnailUrl = req.thumbnailUrl,
                durationSeconds = req.durationSeconds
            )
        }
        model.queueIndex = snap.index
    }

    val actions = object : PlayModeActions {
        override fun close() {
            navigator.showPlayMode = false
        }

        override fun closeAndStop() {
            PlaybackEngine.release()
            navigator.showPlayMode = false
        }

        override fun openSettings() {
            navigator.showPlayMode = false
            navigator.push(DesktopRoute.Settings)
        }

        override fun openDetails() {
            val req = PlaybackEngine.currentRequest() ?: return
            navigator.showPlayMode = false
            VideoPage.open(context, req.copy(startPositionMs = PlaybackEngine.existingSession()?.currentPosition ?: -1L))
        }

        override fun openChannel() {
            val channel = model.channel ?: return
            if (channel.url.isBlank()) return
            navigator.showPlayMode = false
            navigator.push(DesktopRoute.Channel(channel.serviceId, channel.url, channel.name))
        }

        override fun playSuggestion(suggestion: PlayModeSuggestion) {
            scope.launch {
                runCatching { metadata.getStreamInfo(suggestion.serviceId, suggestion.url) }
                    .onSuccess { info ->
                        val request = VideoRequest(
                            serviceId = suggestion.serviceId,
                            url = suggestion.url,
                            title = suggestion.title,
                            uploaderName = suggestion.uploader,
                            uploaderUrl = suggestion.uploaderUrl,
                            thumbnailUrl = suggestion.thumbnailUrl,
                            durationSeconds = suggestion.durationSeconds
                        )
                        PlaybackEngine.playSharedQueue(
                            context = context,
                            requests = listOf(request),
                            infos = listOf(info),
                            startIndex = 0,
                            audio = true
                        )
                    }
                    .onFailure {
                        showToast(context, it.message ?: "Could not start audio playback")
                    }
            }
        }

        override fun loadPlaylists(forSaving: Boolean) {
            scope.launch {
                model.playlistsLoading = true
                val all = db.listAllPlaylists(includeWatchLater = true)
                model.playlists = all.map { summary ->
                    val bm = summary.bookmark
                    if (bm != null) {
                        PlayModePlaylist.Remote(bm.serviceId, bm.url, summary.name)
                    } else {
                        PlayModePlaylist.Local(summary.id, summary.name, summary.videoCount)
                    }
                }
                model.playlistsLoading = false
            }
        }

        override fun openPlaylist(playlist: PlayModePlaylist) {
            when (playlist) {
                is PlayModePlaylist.Local -> scope.launch {
                    val items = db.observePlaylistVideos(playlist.uid).first()
                    if (items.isNotEmpty()) playList(context, items, 0)
                }
                is PlayModePlaylist.Remote -> {
                    navigator.showPlayMode = false
                    navigator.push(DesktopRoute.RemotePlaylist(playlist.serviceId, playlist.url, playlist.name))
                }
            }
        }

        override fun saveToPlaylist(playlist: PlayModePlaylist) {
            val local = playlist as? PlayModePlaylist.Local ?: return
            val info = PlaybackEngine.currentStreamInfo() ?: return
            db.addToPlaylist(local.uid, info.toVideoItem())
            showToast(context, "Saved to ${local.name}")
        }

        override fun createPlaylist(name: String) {
            if (name.isBlank()) return
            val id = db.createPlaylist(name.trim())
            val info = PlaybackEngine.currentStreamInfo()
            if (info != null) db.addToPlaylist(id, info.toVideoItem())
            loadPlaylists(forSaving = true)
        }

        override fun loadLyrics() {
            model.lyricsStatus = PlayModeLyricsStatus.NOT_FOUND
            model.lyrics = emptyList()
        }

        override fun playPause() {
            val session = PlaybackEngine.existingSession() ?: return
            if (session.playbackState == PlaybackConsts.STATE_ENDED) {
                session.seekTo(0L)
                session.play()
            } else if (session.playWhenReady) {
                session.pause()
            } else {
                session.play()
            }
        }

        override fun previous() = PlaybackEngine.skipToPrevious()
        override fun next() = PlaybackEngine.skipToNext()
        override fun seekTo(positionMs: Long) { PlaybackEngine.existingSession()?.seekTo(positionMs) }
        override fun toggleShuffle() = PlaybackEngine.toggleShuffle()
        override fun cycleRepeat() = PlaybackEngine.cycleRepeat()

        override fun share() {
            val req = PlaybackEngine.currentRequest() ?: return
            shareText(context, model.title, req.url, model.title)
        }

        override fun toggleLoved() {
            val info = PlaybackEngine.currentStreamInfo() ?: return
            scope.launch {
                model.loved = withContext(Dispatchers.IO) { db.toggleLoved(info.toVideoItem()) }
            }
        }

        override fun addCurrentToQueue() {
            val req = PlaybackEngine.currentRequest() ?: return
            val added = PlaybackEngine.enqueue(req)
            showToast(context, if (added) "Added to queue" else "Could not add to queue")
        }

        override fun selectQueueItem(index: Int) = PlaybackEngine.playIndex(index)
        override fun removeQueueItem(index: Int) = PlaybackEngine.removeAt(index)
        override fun setPlaybackSpeed(speed: Float) = PlaybackEngine.setPlaybackSpeed(speed)

        override fun openOutput() {
            showToast(context, "Audio output managed by system audio")
        }

        override fun playAsOverlay() {
            openDetails()
        }
    }
}
