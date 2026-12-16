package org.cleanpipe.videopage.playback

import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.platform.PlatformLog
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.VideoRequest
import org.cleanpipe.videopage.data.StreamRepository
import org.cleanpipe.extractor.MediaFormat
import org.cleanpipe.extractor.ServiceList
import org.cleanpipe.extractor.services.youtube.YoutubeParsingHelper
import org.cleanpipe.extractor.services.youtube.YoutubePlaybackRecovery
import org.cleanpipe.extractor.services.youtube.YoutubePlayerClient
import org.cleanpipe.extractor.services.youtube.YoutubeSafariHls
import org.cleanpipe.extractor.stream.DeliveryMethod
import org.cleanpipe.extractor.stream.Stream
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.StreamInfoItem
import org.cleanpipe.extractor.stream.SubtitlesStream

actual object PlaybackEngine {
    private const val TAG = "PlaybackEngine"
    private const val PROGRESS_SAVE_INTERVAL_MS = 30_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var vlcSession: VlcVideoPlaybackSession? = null
    private var appContext: PlatformContext? = null

    private val _player = MutableStateFlow<VideoPlaybackSession?>(null)
    actual val player: StateFlow<VideoPlaybackSession?> = _player.asStateFlow()

    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    internal actual val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()

    private val _failure = MutableStateFlow<PlaybackFailure?>(null)
    internal actual val failure: StateFlow<PlaybackFailure?> = _failure.asStateFlow()

    private val _captionsEnabled = MutableStateFlow(false)
    actual val captionsEnabled: StateFlow<Boolean> = _captionsEnabled.asStateFlow()

    private val _repeatModeFlow = MutableStateFlow(PlaybackConsts.REPEAT_MODE_OFF)
    actual val repeatModeFlow: StateFlow<Int> = _repeatModeFlow.asStateFlow()

    private val _stableVolumeEnabled = MutableStateFlow(false)
    actual val stableVolumeEnabled: StateFlow<Boolean> = _stableVolumeEnabled.asStateFlow()

    private val _sleepTimerState = MutableStateFlow(SleepTimerState())
    actual val sleepTimerState: StateFlow<SleepTimerState> = _sleepTimerState.asStateFlow()

    actual fun currentRequest(): VideoRequest? = _nowPlaying.value?.request
    actual fun currentStreamInfo(): StreamInfo? = _nowPlaying.value?.plan?.info

    private val _subtitleEntries = MutableStateFlow<List<SubtitleParser.CueEntry>>(emptyList())
    internal val subtitleEntries: StateFlow<List<SubtitleParser.CueEntry>> = _subtitleEntries.asStateFlow()

    private var queue: List<VideoRequest> = emptyList()
    private var queueSource: List<VideoRequest> = emptyList()
    private var pendingIndex = 0
    private var sharedInfos: Map<String, StreamInfo> = emptyMap()
    private var audioMode = false
    private var sharedQueueActive = false
    private var sharedShuffle = false
    private var sharedRepeat = PlaybackConsts.REPEAT_MODE_OFF
    private var singleRepeat = PlaybackConsts.REPEAT_MODE_OFF
    private var sharedQueueTitle: String? = null

    private var loadJob: Job? = null
    private var subtitleJob: Job? = null
    private var lazyLoadJob: Job? = null
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var markedViewed = false
    private var retriedExpiredLinks = false

    data class DesktopQueueSnapshot(
        val items: List<VideoRequest> = emptyList(),
        val index: Int = 0,
        val audioMode: Boolean = false,
        val queueTitle: String? = null,
        val shuffled: Boolean = false,
        val repeatMode: Int = PlaybackConsts.REPEAT_MODE_OFF
    )

    private val _queueSnapshot = MutableStateFlow(DesktopQueueSnapshot())
    val queueSnapshot: StateFlow<DesktopQueueSnapshot> = _queueSnapshot.asStateFlow()

    private fun obtainSession(context: PlatformContext): VlcVideoPlaybackSession {
        appContext = context
        vlcSession?.let { return it }
        val host = VideoPage.host
        val session = VlcVideoPlaybackSession(
            seekStepProvider = { host.preferences.seekStepMs },
            onStateChanged = { scope.launch { handlePlaybackStateChanged() } },
            onEnded = { scope.launch { handleEnded() } },
            onError = { reason -> scope.launch { handleError(reason) } }
        )
        session.setSpeed(host.preferences.playbackSpeed)
        _captionsEnabled.value = host.preferences.captionsEnabled
        vlcSession = session
        _player.value = session
        return session
    }

    private fun handlePlaybackStateChanged() {
        publishSnapshot()
        val session = vlcSession ?: return
        if (session.playWhenReady && VideoPage.host.isBackgroundPlaybackActive()) {
            appContext?.let { VideoPage.host.onPlaybackStarting(it) }
        }
        if (session.isPlaying) {
            markViewedOnce()
            startSavingProgress()
        } else {
            progressJob?.cancel()
            saveProgress()
        }
    }

    private fun handleEnded() {
        saveProgress()
        if (_sleepTimerState.value.option == SleepTimerOption.END_OF_VIDEO) {
            setSleepTimer(SleepTimerOption.OFF)
            vlcSession?.pause()
            return
        }
        if (!sharedQueueActive && singleRepeat == PlaybackConsts.REPEAT_MODE_ONE) {
            vlcSession?.seekTo(0)
            vlcSession?.play()
            return
        }
        maybePlayNext()
    }

    actual fun warmUp(context: PlatformContext) {
        scope.launch(Dispatchers.IO) {
            obtainSession(context).ensureInitialized()
        }
    }

    actual fun existingSession(): VideoPlaybackSession? = vlcSession

    actual val isInUse: Boolean
        get() = _nowPlaying.value != null || loadJob?.isActive == true || lazyLoadJob?.isActive == true

    actual fun isLive(): Boolean = _nowPlaying.value?.plan?.live != null

    actual val hasSharedQueue: Boolean
        get() = sharedQueueActive

    actual val shuffled: Boolean
        get() = sharedQueueActive && sharedShuffle

    actual val repeatMode: Int
        get() = if (sharedQueueActive) sharedRepeat else singleRepeat

    actual fun play(
        context: PlatformContext,
        request: VideoRequest,
        info: StreamInfo,
        startPositionMs: Long,
        playWhenReady: Boolean,
        requestedQuality: String?,
        refreshingExpiredLinks: Boolean,
        requestedAudioTrackId: String?
    ) {
        val session = obtainSession(context)
        val host = VideoPage.host
        if (queue.none { it.url == request.url }) {
            queue = emptyList()
            queueSource = emptyList()
            sharedInfos = emptyMap()
            sharedQueueActive = false
            audioMode = false
        }
        loadJob?.cancel()
        subtitleJob?.cancel()
        lazyLoadJob?.cancel()
        lazyLoadJob = null
        _failure.value = null
        _subtitleEntries.value = emptyList()
        markedViewed = false
        retriedExpiredLinks = refreshingExpiredLinks

        val preferences = selectionPreferences()
        val captionsOn = _captionsEnabled.value
        loadJob = scope.launch {
            val prepared = withContext(Dispatchers.Default) {
                val plan = StreamSelector.select(
                    info = info,
                    preferences = preferences,
                    requestedQuality = requestedQuality,
                    requestedAudioTrackId = requestedAudioTrackId
                )
                if (!plan.isPlayable) return@withContext null
                val start = when {
                    startPositionMs >= 0 -> startPositionMs
                    plan.live != null -> 0L
                    else -> runCatching { host.history.resumePositionMs(info) }.getOrNull() ?: 0L
                }
                plan to start
            }
            if (prepared == null) {
                _failure.value = PlaybackFailure(request, IllegalStateException("No playable streams"))
                return@launch
            }
            val (plan, startMs) = prepared
            if (playWhenReady) host.onPlaybackStarting(context)
            session.renderVideoFrames = !audioMode
            _nowPlaying.value = NowPlaying(request, plan)
            pendingIndex = queueSource.indexOfFirst { it.url == request.url }.takeIf { it >= 0 } ?: pendingIndex
            publishSnapshot()

            val mrlAndOptions = withContext(Dispatchers.IO) {
                buildVlcMedia(plan, audioMode, host.userAgent)
            }
            if (mrlAndOptions == null) {
                _failure.value = PlaybackFailure(request, IllegalStateException("No playable stream URL"))
                return@launch
            }
            val (mrl, options, bridgedSeekable) = mrlAndOptions
            val knownDuration = if (info.duration > 0) info.duration * 1000L else PlaybackConsts.TIME_UNSET
            val started = withContext(Dispatchers.IO) {
                session.openMedia(
                    mrl = mrl,
                    options = options,
                    startPositionMs = startMs,
                    playWhenReady = playWhenReady,
                    knownDurationMs = knownDuration,
                    isLive = plan.live != null,
                    bridgedSeekable = bridgedSeekable
                )
            }
            if (!started) {
                _failure.value = PlaybackFailure(
                    request,
                    IllegalStateException("VLC could not start playback (ensure libvlc plugins are installed)")
                )
            } else if (captionsOn) {
                preferredSubtitle(plan)?.let { loadSubtitles(it) }
            }
        }
    }

    private data class VlcMediaSpec(
        val mrl: String,
        val options: List<String>,
        val bridgedSeekable: Boolean = false
    )

    private fun proxyStreamUrl(
        url: String,
        stream: Stream?,
        info: StreamInfo,
        userAgent: String
    ): Pair<String, Boolean> {
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return url to false
        }
        val isYoutube = info.serviceId == ServiceList.YouTube.serviceId
        val isSafariHls = isYoutube && (
            (stream != null && YoutubeSafariHls.isStream(stream)) ||
                (stream == null && info.videoStreams.any(YoutubeSafariHls::isStream))
            )
        val headers = LinkedHashMap<String, String>()
        headers["User-Agent"] = when {
            isSafariHls -> YoutubePlayerClient.WEB_SAFARI.getUserAgent(null)
            isYoutube -> YoutubePlayerClient.ofStreamingUrl(url).map { it.getUserAgent(null) }.orElse(userAgent)
            else -> userAgent
        }
        if (isSafariHls || (isYoutube && YoutubeParsingHelper.isWebStreamingUrl(url))) {
            headers["Origin"] = "https://www.youtube.com"
            headers["Referer"] = "https://www.youtube.com/"
            headers["Sec-Fetch-Dest"] = "empty"
            headers["Sec-Fetch-Mode"] = "cors"
            headers["Sec-Fetch-Site"] = "cross-site"
        }
        val isHls = stream?.deliveryMethod == DeliveryMethod.HLS || url.contains(".m3u8", ignoreCase = true)
        if (isHls && DesktopMediaProxy.shouldBridgeHlsToMp4) {
            return DesktopMediaProxy.registerHlsMp4Bridge(VideoPage.host.httpClient, url, headers) to true
        }
        return DesktopMediaProxy.register(VideoPage.host.httpClient, url, headers, rewriteHls = isHls) to false
    }

    private fun buildVlcMedia(
        plan: PlaybackPlan,
        audioOnly: Boolean,
        userAgent: String
    ): VlcMediaSpec? {
        val baseOptions = mutableListOf<String>()
        if (plan.live != null) {
            val (proxied, _) = proxyStreamUrl(plan.live.url, null, plan.info, userAgent)
            return VlcMediaSpec(proxied, baseOptions, bridgedSeekable = false)
        }
        if (audioOnly) {
            val chosen = plan.audio?.takeIf { it.content.isNotEmpty() }
                ?: plan.video?.takeIf { it.content.isNotEmpty() }
                ?: return null
            baseOptions += ":no-video"
            val (proxied, bridged) = proxyStreamUrl(chosen.content, chosen, plan.info, userAgent)
            return VlcMediaSpec(proxied, baseOptions, bridged)
        }
        val video = plan.video
        val audio = plan.audio
        return when {
            video != null && video.content.isNotEmpty() -> {
                if (video.isVideoOnly && audio != null && audio.content.isNotEmpty()) {
                    val (proxiedAudio, _) = proxyStreamUrl(audio.content, audio, plan.info, userAgent)
                    baseOptions += ":input-slave=$proxiedAudio"
                }
                val (proxied, bridged) = proxyStreamUrl(video.content, video, plan.info, userAgent)
                VlcMediaSpec(proxied, baseOptions, bridged)
            }
            audio != null && audio.content.isNotEmpty() -> {
                val (proxied, bridged) = proxyStreamUrl(audio.content, audio, plan.info, userAgent)
                VlcMediaSpec(proxied, baseOptions, bridged)
            }
            else -> null
        }
    }

    private fun loadSubtitles(track: SubtitlesStream) {
        val url = track.content.takeIf { it.isNotEmpty() } ?: return
        subtitleJob?.cancel()
        subtitleJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder().url(url).build()
                VideoPage.host.httpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                    resp.body.string()
                }
            }.onSuccess { body ->
                _subtitleEntries.value = SubtitleParser.parse(body)
            }.onFailure {
                PlatformLog.w(TAG, "Could not load subtitles from $url", it)
            }
        }
    }

    /** Switches to another entry of the quality menu (null: the default), keeping the position. */
    actual fun changeQuality(context: PlatformContext, label: String?) {
        val current = _nowPlaying.value ?: return
        val session = vlcSession ?: return
        val chosenAudio = current.plan.selectedAudioTrackId?.takeIf { current.plan.audioChosenByUser }
        play(
            context = context,
            request = current.request,
            info = current.plan.info,
            startPositionMs = session.currentPosition,
            playWhenReady = session.playWhenReady,
            requestedQuality = label,
            requestedAudioTrackId = chosenAudio
        )
    }

    /** Switches to another audio track (null: the default), keeping quality and playback position. */
    actual fun changeAudioTrack(context: PlatformContext, trackId: String?) {
        val current = _nowPlaying.value ?: return
        val session = vlcSession ?: return
        val chosenQuality = current.plan.selectedQuality?.takeIf { current.plan.qualityChosenByUser }
        play(
            context = context,
            request = current.request,
            info = current.plan.info,
            startPositionMs = session.currentPosition,
            playWhenReady = session.playWhenReady,
            requestedQuality = chosenQuality,
            requestedAudioTrackId = trackId
        )
    }

    actual fun setPlaybackSpeed(speed: Float) {
        VideoPage.host.preferences.playbackSpeed = speed
        vlcSession?.setSpeed(speed)
    }

    actual fun toggleShuffle() = setShuffleEnabled(!shuffled)

    actual fun setShuffleEnabled(enabled: Boolean) {
        if (!sharedQueueActive || sharedShuffle == enabled) return
        sharedShuffle = enabled
        val currentUrl = _nowPlaying.value?.request?.url
        queue = if (enabled) {
            val current = queueSource.firstOrNull { it.url == currentUrl }
            listOfNotNull(current) + queueSource.filter { it.url != currentUrl }.shuffled()
        } else {
            queueSource
        }
        publishSnapshot()
    }

    actual fun skipToNext() = skipSharedQueue(1)

    actual fun skipToPrevious() = skipSharedQueue(-1)

    private fun skipSharedQueue(delta: Int) {
        if (!sharedQueueActive) return
        val context = appContext ?: return
        val currentUrl = _nowPlaying.value?.request?.url
        val visibleQueue = if (sharedShuffle && queue.isNotEmpty()) queue else queueSource
        val position = if (currentUrl == null) {
            visibleQueue.indexOfFirst { it.url == queueSource.getOrNull(pendingIndex)?.url }
        } else {
            visibleQueue.indexOfFirst { it.url == currentUrl }
        }
        if (position !in visibleQueue.indices) return
        val target = if (position + delta in visibleQueue.indices) {
            visibleQueue[position + delta]
        } else if (sharedRepeat == PlaybackConsts.REPEAT_MODE_ALL) {
            if (delta > 0) visibleQueue.first() else visibleQueue.last()
        } else {
            if (delta < 0 && position == 0) {
                existingSession()?.seekTo(0L)
            }
            return
        }
        val sourceIndex = queueSource.indexOfFirst { it.url == target.url }
        if (sourceIndex >= 0) playSharedIndex(context, sourceIndex, true, reshuffle = false)
    }

    actual fun cycleRepeat() {
        if (!sharedQueueActive) return
        sharedRepeat = when (sharedRepeat) {
            PlaybackConsts.REPEAT_MODE_OFF -> PlaybackConsts.REPEAT_MODE_ONE
            PlaybackConsts.REPEAT_MODE_ONE -> PlaybackConsts.REPEAT_MODE_ALL
            else -> PlaybackConsts.REPEAT_MODE_OFF
        }
        publishSnapshot()
    }

    actual fun setRepeatMode(mode: Int) {
        require(mode in PlaybackConsts.REPEAT_MODE_OFF..PlaybackConsts.REPEAT_MODE_ALL)
        if (sharedQueueActive) {
            sharedRepeat = mode
        } else {
            singleRepeat = mode
        }
        _repeatModeFlow.value = repeatMode
        publishSnapshot()
    }

    actual fun setStableVolumeEnabled(enabled: Boolean) {
        _stableVolumeEnabled.value = enabled
    }

    actual fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        val durationMs = option.durationMs
        if (option == SleepTimerOption.OFF) {
            _sleepTimerState.value = SleepTimerState()
            return
        }
        if (durationMs == null || durationMs < 0L) {
            _sleepTimerState.value = SleepTimerState(option = option, endTimeMs = null)
            return
        }
        val endTimeMs = System.currentTimeMillis() + durationMs
        _sleepTimerState.value = SleepTimerState(option = option, endTimeMs = endTimeMs)
        sleepTimerJob = scope.launch {
            delay(durationMs)
            vlcSession?.pause()
            _sleepTimerState.value = SleepTimerState()
        }
    }

    actual fun remainingSleepMinutes(): Int? {
        val end = _sleepTimerState.value.endTimeMs ?: return null
        val remainingMs = (end - System.currentTimeMillis()).coerceAtLeast(0L)
        return ((remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
    }

    actual fun setCaptionsEnabled(enabled: Boolean, context: PlatformContext) {
        VideoPage.host.preferences.captionsEnabled = enabled
        _captionsEnabled.value = enabled
        if (!enabled) {
            subtitleJob?.cancel()
            _subtitleEntries.value = emptyList()
        } else {
            val plan = _nowPlaying.value?.plan ?: return
            preferredSubtitle(plan)?.let { loadSubtitles(it) }
        }
    }

    private fun preferredSubtitle(plan: PlaybackPlan): SubtitlesStream? {
        val tracks = plan.subtitles
        if (tracks.isEmpty()) return null
        val deviceLanguage = Locale.getDefault().language
        fun SubtitlesStream.language() = languageTag.orEmpty().substringBefore('-')
        return tracks.firstOrNull { it.language() == deviceLanguage && !it.isAutoGenerated }
            ?: tracks.firstOrNull { it.language() == deviceLanguage }
            ?: tracks.firstOrNull { it.language() == "en" && !it.isAutoGenerated }
            ?: tracks.firstOrNull { !it.isAutoGenerated }
            ?: tracks.first()
    }

    actual fun setVideoTrackEnabled(enabled: Boolean) {
        vlcSession?.renderVideoFrames = enabled && !audioMode
    }

    actual fun release() {
        loadJob?.cancel()
        subtitleJob?.cancel()
        lazyLoadJob?.cancel()
        lazyLoadJob = null
        progressJob?.cancel()
        saveProgress()
        queue = emptyList()
        queueSource = emptyList()
        sharedInfos = emptyMap()
        sharedQueueActive = false
        audioMode = false
        sharedQueueTitle = null
        sharedShuffle = false
        sharedRepeat = PlaybackConsts.REPEAT_MODE_OFF
        vlcSession?.release()
        vlcSession = null
        _player.value = null
        _nowPlaying.value = null
        _failure.value = null
        _subtitleEntries.value = emptyList()
        publishSnapshot()
    }

    actual fun clearFailure() {
        _failure.value = null
    }

    private fun handleError(reason: String) {
        val session = vlcSession ?: return
        val current = _nowPlaying.value ?: return
        val context = appContext ?: return
        val info = current.plan.info

        if (!retriedExpiredLinks) {
            val position = session.currentPosition
            val playWhenReady = session.playWhenReady
            retriedExpiredLinks = true
            if (info.serviceId == ServiceList.YouTube.serviceId) {
                if (info.videoStreams.any(YoutubeSafariHls::isStream)) {
                    YoutubeSafariHls.reportPlaybackFailure(info.id)
                }
                val failingUrl = current.plan.video?.content ?: current.plan.audio?.content
                if (failingUrl != null) {
                    YoutubePlaybackRecovery.reportFailure(info.id, failingUrl)
                }
            }
            session.stop()
            scope.launch {
                runCatching {
                    StreamRepository.load(info.serviceId, current.request.url, forceRefresh = true)
                }.onSuccess { fresh ->
                    if (_nowPlaying.value !== current || vlcSession !== session) return@onSuccess
                    play(
                        context = context,
                        request = current.request,
                        info = fresh,
                        startPositionMs = position,
                        playWhenReady = playWhenReady,
                        requestedQuality = null,
                        refreshingExpiredLinks = true
                    )
                }.onFailure { err ->
                    PlatformLog.w(TAG, "Playback recovery failed for ${current.request.url}", err)
                    if (_nowPlaying.value === current && vlcSession === session) {
                        _failure.value = PlaybackFailure(current.request, err)
                    }
                }
            }
            return
        }
        PlatformLog.w(TAG, "Playback failed for ${current.request.url}: $reason")
        _failure.value = PlaybackFailure(current.request, IllegalStateException(reason))
    }

    actual fun setAudioOnly(audioOnly: Boolean) {
        audioMode = audioOnly
        setVideoTrackEnabled(!audioOnly)
        publishSnapshot()
        if (audioOnly && vlcSession?.isPlaying == true) {
            markedViewed = false
            markViewedOnce()
        }
    }

    actual fun onOverlayVisibilityChanged(visible: Boolean) {
        setVideoTrackEnabled(visible && !audioMode)
    }

    fun playSharedQueue(
        context: PlatformContext,
        requests: List<VideoRequest>,
        infos: List<StreamInfo>,
        startIndex: Int,
        audio: Boolean,
        queueTitle: String? = null
    ) {
        require(requests.size == infos.size && requests.isNotEmpty())
        playSharedQueue(
            context = context,
            requests = requests,
            startIndex = startIndex,
            audio = audio,
            queueTitle = queueTitle,
            preloadedInfos = infos.associateBy { it.url }
        )
    }

    fun playSharedQueue(
        context: PlatformContext,
        requests: List<VideoRequest>,
        startIndex: Int,
        audio: Boolean,
        queueTitle: String? = null,
        preloadedInfos: Map<String, StreamInfo> = emptyMap()
    ) {
        if (requests.isEmpty()) return
        sharedQueueActive = true
        queueSource = requests
        queue = emptyList()
        sharedQueueTitle = queueTitle?.takeIf { it.isNotBlank() }
        sharedShuffle = false
        sharedRepeat = PlaybackConsts.REPEAT_MODE_OFF
        pendingIndex = startIndex.coerceIn(requests.indices)
        sharedInfos = preloadedInfos
        audioMode = audio
        playSharedIndex(context, pendingIndex, true)
    }

    private fun playSharedIndex(
        context: PlatformContext,
        index: Int,
        playWhenReady: Boolean,
        startPositionMs: Long = -1,
        reshuffle: Boolean = false
    ) {
        if (!sharedQueueActive || index !in queueSource.indices) return
        appContext = context
        pendingIndex = index
        val orderedRequests = if (sharedShuffle) {
            if (reshuffle || queue.isEmpty()) {
                val current = queueSource[index]
                listOf(current) + queueSource.filterIndexed { i, _ -> i != index }.shuffled()
            } else {
                queue
            }
        } else {
            queueSource
        }
        val request = queueSource[index]
        val info = sharedInfos[request.url]
        queue = orderedRequests
        publishSnapshot()
        if (info != null) {
            play(context, request, info, startPositionMs, playWhenReady)
            return
        }
        lazyLoadJob?.cancel()
        lazyLoadJob = scope.launch {
            val loaded = runCatching { StreamRepository.load(request.serviceId, request.url) }
                .onFailure { PlatformLog.w(TAG, "Could not load ${request.url}", it) }
                .getOrNull()
            if (!sharedQueueActive || queueSource.getOrNull(index)?.url != request.url) return@launch
            lazyLoadJob = null
            if (loaded == null) {
                _failure.value = PlaybackFailure(request, IllegalStateException("Could not load queued stream"))
                playFromQueue(context, orderedRequests.indexOfFirst { it.url == request.url } + 1)
                return@launch
            }
            sharedInfos = sharedInfos + (loaded.url to loaded)
            play(context, request, loaded, startPositionMs, playWhenReady)
        }
    }

    fun enqueueShared(request: VideoRequest, info: StreamInfo): Boolean {
        if (!audioMode || queueSource.isEmpty()) return false
        if (queueSource.none { it.url == request.url }) {
            sharedInfos = sharedInfos + (info.url to info)
        }
        val originalQueue = queueSource
        queueSource = originalQueue + request
        queue = if (sharedShuffle) queue + request else queueSource
        publishSnapshot()
        return true
    }

    actual fun playIndex(index: Int) {
        val context = appContext ?: return
        if (sharedQueueActive) {
            val visible = if (sharedShuffle && queue.isNotEmpty()) queue else queueSource
            val target = visible.getOrNull(index) ?: return
            val sourceIndex = queueSource.indexOfFirst { it.url == target.url }
            if (sourceIndex >= 0) playSharedIndex(context, sourceIndex, true, reshuffle = false)
        } else if (index in queue.indices) {
            playFromQueue(context, index)
        }
    }

    actual fun removeAt(index: Int) {
        if (sharedQueueActive) {
            val visible = if (sharedShuffle && queue.isNotEmpty()) queue else queueSource
            if (index !in visible.indices) return
            val currentUrl = _nowPlaying.value?.request?.url
            val selectedUrl = currentUrl ?: queueSource.getOrNull(pendingIndex)?.url
            val removed = visible[index]
            queueSource = queueSource.filterNot { it.url == removed.url }
            sharedInfos = sharedInfos - removed.url
            val updatedVisible = visible.filterNot { it.url == removed.url }
            queue = if (sharedShuffle) updatedVisible else queueSource
            if (queueSource.isEmpty()) {
                release()
            } else if (removed.url == selectedUrl) {
                val next = updatedVisible.getOrNull(index) ?: updatedVisible.lastOrNull()
                val nextSourceIndex = next?.let { candidate ->
                    queueSource.indexOfFirst { it.url == candidate.url }
                } ?: -1
                val context = appContext
                if (next == null || nextSourceIndex < 0) {
                    release()
                } else if (context == null) {
                    pendingIndex = nextSourceIndex
                    publishSnapshot()
                } else {
                    playSharedIndex(context, nextSourceIndex, true, reshuffle = false)
                }
            } else {
                publishSnapshot()
            }
            return
        }
        if (index !in queue.indices) return
        val currentUrl = _nowPlaying.value?.request?.url
        val removed = queue[index]
        queue = queue.toMutableList().apply { removeAt(index) }
        if (queue.isEmpty()) {
            release()
        } else if (removed.url == currentUrl) {
            val context = appContext ?: return
            playFromQueue(context, index.coerceAtMost(queue.lastIndex))
        }
    }

    actual fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (sharedQueueActive) {
            val visible = if (sharedShuffle && queue.isNotEmpty()) queue else queueSource
            if (fromIndex !in visible.indices || toIndex !in visible.indices || fromIndex == toIndex) {
                return
            }
            val reordered = visible.toMutableList().apply {
                val moved = removeAt(fromIndex)
                add(toIndex, moved)
            }
            val currentUrl = _nowPlaying.value?.request?.url
                ?: queueSource.getOrNull(pendingIndex)?.url
            if (sharedShuffle) {
                queue = reordered
            } else {
                queueSource = reordered
                queue = reordered
            }
            if (currentUrl != null) {
                val newSourceIdx = queueSource.indexOfFirst { it.url == currentUrl }
                if (newSourceIdx >= 0) pendingIndex = newSourceIdx
            }
            publishSnapshot()
            return
        }
        if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) return
        queue = queue.toMutableList().apply {
            val moved = removeAt(fromIndex)
            add(toIndex, moved)
        }
        publishSnapshot()
    }

    actual fun setQueue(requests: List<VideoRequest>) {
        queue = requests
    }

    actual fun enqueue(request: VideoRequest): Boolean {
        val current = _nowPlaying.value?.request ?: return false
        if (queue.none { it.url == current.url }) queue = listOf(current)
        if (queue.none { it.url == request.url }) queue = queue + request
        return true
    }

    private fun maybePlayNext() {
        val current = _nowPlaying.value ?: return
        val context = appContext ?: return
        if (sharedQueueActive) {
            val visibleQueue = if (sharedShuffle) queue else queueSource
            val position = visibleQueue.indexOfFirst { it.url == current.request.url }
            when {
                sharedRepeat == PlaybackConsts.REPEAT_MODE_ONE -> {
                    vlcSession?.seekTo(0)
                    vlcSession?.play()
                }
                position >= 0 && position + 1 < visibleQueue.size -> {
                    playFromQueue(context, position + 1)
                }
                sharedRepeat == PlaybackConsts.REPEAT_MODE_ALL && visibleQueue.isNotEmpty() -> {
                    if (visibleQueue.size == 1) {
                        vlcSession?.seekTo(0)
                        vlcSession?.play()
                    } else {
                        playFromQueue(context, 0)
                    }
                }
            }
            return
        }
        val position = queue.indexOfFirst { it.url == current.request.url }
        if (position >= 0) {
            playFromQueue(context, position + 1)
            return
        }
        if (!VideoPage.host.preferences.autoplayNext) return
        val next = current.plan.info.relatedItems.filterIsInstance<StreamInfoItem>().firstOrNull() ?: return
        scope.launch {
            runCatching { StreamRepository.load(next.serviceId, next.url) }
                .onSuccess { info ->
                    play(context, VideoRequest.of(next), info, startPositionMs = 0, playWhenReady = true)
                }
                .onFailure { PlatformLog.w(TAG, "Could not load the next video", it) }
        }
    }

    private fun playFromQueue(context: PlatformContext, index: Int) {
        val snapshot = if (sharedQueueActive && sharedShuffle) queue else {
            if (sharedQueueActive) queueSource else queue
        }
        scope.launch {
            for (next in snapshot.drop(index)) {
                val info = runCatching {
                    sharedInfos[next.url] ?: StreamRepository.load(next.serviceId, next.url)
                }.onFailure { PlatformLog.w(TAG, "Skipping queued video ${next.url}", it) }
                    .getOrNull() ?: continue
                if (sharedQueueActive) {
                    val visible = if (sharedShuffle) queue else queueSource
                    if (visible !== snapshot || visible.indexOfFirst { it.url == next.url } < 0) return@launch
                    val sourceIndex = queueSource.indexOfFirst { it.url == next.url }
                    if (sourceIndex >= 0) playSharedIndex(context, sourceIndex, true, reshuffle = false)
                } else {
                    if (queue !== snapshot) return@launch
                    play(context, next, info, startPositionMs = -1, playWhenReady = true)
                }
                return@launch
            }
        }
    }

    private fun startSavingProgress() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                delay(PROGRESS_SAVE_INTERVAL_MS)
                saveProgress()
            }
        }
    }

    private fun saveProgress() {
        val session = vlcSession ?: return
        val current = _nowPlaying.value ?: return
        if (current.plan.live != null) return
        val position = if (session.playbackState == PlaybackConsts.STATE_ENDED) session.duration else session.currentPosition
        val info = current.plan.info
        scope.launch {
            runCatching { VideoPage.host.history.saveProgress(info, position) }
                .onFailure { PlatformLog.w(TAG, "Could not save progress", it) }
        }
    }

    private fun markViewedOnce() {
        if (markedViewed) return
        markedViewed = true
        val info = _nowPlaying.value?.plan?.info ?: return
        val inPlayMode = audioMode
        scope.launch {
            runCatching { VideoPage.host.history.markViewed(info, inPlayMode = inPlayMode) }
                .onFailure { PlatformLog.w(TAG, "Could not record the view", it) }
        }
    }

    private fun selectionPreferences(): SelectionPreferences {
        val preferences = VideoPage.host.preferences
        return SelectionPreferences(
            preferredResolution = preferences.preferredResolution(),
            preferredFormat = when (preferences.preferredVideoFormat) {
                "mp4" -> MediaFormat.MPEG_4
                "webm" -> MediaFormat.WEBM
                else -> null
            },
            showHigherResolutions = preferences.showHigherResolutions
        )
    }

    private fun publishSnapshot() {
        val visibleQueue = if (sharedQueueActive) {
            if (sharedShuffle && queue.isNotEmpty()) queue else queueSource
        } else {
            queue
        }
        val currentUrl = _nowPlaying.value?.request?.url
        val match = if (currentUrl == null) -1 else visibleQueue.indexOfFirst { it.url == currentUrl }
        val index = if (match >= 0) match else pendingIndex
        _queueSnapshot.value = DesktopQueueSnapshot(
            items = visibleQueue,
            index = index.coerceIn(0, maxOf(0, visibleQueue.lastIndex)),
            audioMode = audioMode,
            queueTitle = sharedQueueTitle,
            shuffled = shuffled,
            repeatMode = repeatMode
        )
        _repeatModeFlow.value = repeatMode
    }
}
