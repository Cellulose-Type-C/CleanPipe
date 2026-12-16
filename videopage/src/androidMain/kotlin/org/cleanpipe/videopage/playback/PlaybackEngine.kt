package org.cleanpipe.videopage.playback

import android.content.Context
import android.content.Intent
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.Subtitle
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
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.VideoPagePlayback
import org.cleanpipe.videopage.VideoRequest
import org.cleanpipe.videopage.data.Images
import org.cleanpipe.videopage.data.StreamRepository
import org.cleanpipe.videopage.ui.PageController
import org.cleanpipe.videopage.ui.PageMode
import org.cleanpipe.extractor.MediaFormat
import org.cleanpipe.extractor.ServiceList
import org.cleanpipe.extractor.services.youtube.YoutubePlaybackRecovery
import org.cleanpipe.extractor.services.youtube.YoutubeSafariHls
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.StreamInfoItem
import org.cleanpipe.extractor.stream.SubtitlesStream

/**
 * The one place that owns the ExoPlayer instance. The page drives it directly (same process);
 * [PlaybackService] shares it with the system through a media session, which gives background
 * playback, the notification and lock-screen controls.
 */
@OptIn(UnstableApi::class)
actual object PlaybackEngine {
    private const val TAG = "PlaybackEngine"
    private const val PROGRESS_SAVE_INTERVAL_MS = 30_000L
    private const val MAX_TRANSIENT_RETRIES = 2
    private const val MAX_YOUTUBE_REFUSAL_RETRIES = 5

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var exoPlayer: ExoPlayer? = null
    private var sourceBuilder: MediaSourceBuilder? = null
    private var appContext: Context? = null

    private val _player = MutableStateFlow<VideoPlaybackSession?>(null)
    actual val player: StateFlow<VideoPlaybackSession?> = _player.asStateFlow()

    private val _rawPlayer = MutableStateFlow<Player?>(null)
    val rawPlayer: StateFlow<Player?> = _rawPlayer.asStateFlow()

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

    private val _activeSubtitle = MutableStateFlow<Subtitle?>(null)
    internal val activeSubtitle: StateFlow<Subtitle?> = _activeSubtitle.asStateFlow()

    actual fun currentRequest(): VideoRequest? = _nowPlaying.value?.request
    actual fun currentStreamInfo(): StreamInfo? = _nowPlaying.value?.plan?.info
    fun isAudioOnly(): Boolean = audioMode

    /**
     * Videos to play one after another (a playlist's "Play all", or videos added to the queue).
     * Empty when the user is just watching one video; autoplay then picks the next one.
     */
    private var queue: List<VideoRequest> = emptyList()
    private var queueSource: List<VideoRequest> = emptyList()
    private var pendingIndex = 0
    private var sharedInfos: Map<String, StreamInfo> = emptyMap()
    private var audioMode = false
    private var sharedQueueActive = false
    private var sharedShuffle = false
    private var sharedRepeat = Player.REPEAT_MODE_OFF
    private var sharedQueueTitle: String? = null
    private val _publicSnapshot = MutableStateFlow(VideoPagePlayback.Snapshot())
    val publicSnapshot: StateFlow<VideoPagePlayback.Snapshot> = _publicSnapshot.asStateFlow()

    private var serviceStarted = false
    private var activeService: PlaybackService? = null
    private var loadJob: Job? = null
    private var subtitleJob: Job? = null
    private var cachedSubtitle: Pair<String, Subtitle>? = null
    private var lazyLoadJob: Job? = null
    private var progressJob: Job? = null
    private var markedViewed = false
    private var pageOverlayVisible = true
    private var popupOverlayVisible = false
    private var mediaRefusalRetries = 0
    private var mediaRefusalRetryInFlight = false
    private var retryJob: Job? = null
    private var transientRetries = 0
    private var transientRetryUrl: String? = null
    private var sleepTimerJob: Job? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null

    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            publishSnapshot()
            // Resuming a prepared video from the page or notification also hands over playback.
            if (playWhenReady && VideoPage.host.isBackgroundPlaybackActive()) {
                appContext?.let { VideoPage.host.onPlaybackStarting(it) }
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            publishSnapshot()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _repeatModeFlow.value = this@PlaybackEngine.repeatMode
            publishSnapshot()
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            applyStableVolume(audioSessionId)
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION &&
                _sleepTimerState.value.option == SleepTimerOption.END_OF_VIDEO
            ) {
                setSleepTimer(SleepTimerOption.OFF)
                exoPlayer?.pause()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                // Recreate the media session if the system tore it down mid-playback.
                if (!serviceStarted) ensureService()
                markViewedOnce()
                startSavingProgress()
            } else {
                progressJob?.cancel()
                saveProgress()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                // A successful preparation clears any transient failure bookkeeping.
                transientRetries = 0
                transientRetryUrl = null
            } else if (playbackState == Player.STATE_ENDED) {
                saveProgress()
                if (_sleepTimerState.value.option == SleepTimerOption.END_OF_VIDEO) {
                    setSleepTimer(SleepTimerOption.OFF)
                    exoPlayer?.pause()
                    return
                }
                maybePlayNext()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            handleError(error)
        }
    }

    /** Returns the player, creating it (and starting the session service) when needed. */
    fun obtainPlayer(context: Context): ExoPlayer {
        exoPlayer?.let { return it }
        val app = context.applicationContext
        appContext = app
        val host = VideoPage.host
        val player = ExoPlayer.Builder(app, DefaultRenderersFactory(app).setEnableDecoderFallback(true))
            .setLoadControl(
                // Start once 2.5 s are buffered (opening should feel instant) but keep filling
                // to 30 s afterwards: the previous 15 s ceiling starved ABR of the runway it
                // needs to ride out bandwidth dips, which showed as repeated mid-video rebuffers.
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(30_000, 50_000, 2_500, 5_000)
                    .build()
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            // Don't pause on ACTION_AUDIO_BECOMING_NOISY: flaky headset-jack detection on
            // some tablets fires it spuriously mid-playback. Playback continues on the
            // speaker instead of stopping in every app scenario.
            .setHandleAudioBecomingNoisy(false)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(host.preferences.seekStepMs)
            .setSeekForwardIncrementMs(host.preferences.seekStepMs)
            .build()
        player.addListener(listener)
        player.setPlaybackSpeed(host.preferences.playbackSpeed)
        _captionsEnabled.value = host.preferences.captionsEnabled

        exoPlayer = player
        sourceBuilder = MediaSourceBuilder(app, host.httpClient, host.userAgent)
        _rawPlayer.value = player
        _player.value = AndroidVideoPlaybackSession(player)
        return player
    }

    /**
     * Builds the player ahead of time (call when the app is idle), so the first video opens
     * without the cost of creating it.
     */
    actual fun warmUp(context: PlatformContext) {
        obtainPlayer(context)
    }

    /** The session service shows the notification and keeps playing in the background. */
    private fun ensureService() {
        if (serviceStarted) return
        val app = appContext ?: return
        serviceStarted = true
        app.startService(Intent(app, PlaybackService::class.java))
    }

    internal fun onServiceCreated(service: PlaybackService) {
        activeService = service
        serviceStarted = true
    }

    internal fun onServiceDestroyed(service: PlaybackService) {
        if (activeService !== service) return
        activeService = null
        serviceStarted = false
        // A MediaSessionService can be torn down by the system without the user choosing to
        // stop playback. Preserve the queue, index, position and player in that case; the next
        // playback event recreates the service. Only an idle player is safe to fully release.
        if (isInUse) {
            publishSnapshot()
        } else {
            release()
        }
    }

    /** The player if it exists, without creating one. */
    fun existingPlayer(): ExoPlayer? = exoPlayer

    actual fun existingSession(): VideoPlaybackSession? = exoPlayer?.let(::AndroidVideoPlaybackSession)

    /** Whether a video is loading, playing or paused, as opposed to a player only warmed up. */
    actual val isInUse: Boolean
        get() = _nowPlaying.value != null || loadJob?.isActive == true ||
            lazyLoadJob?.isActive == true

    actual fun isLive(): Boolean = _nowPlaying.value?.plan?.live != null

    /** Whether Play Mode's queue, rather than a single video, owns the shared player. */
    actual val hasSharedQueue: Boolean
        get() = sharedQueueActive

    /** The queue order Play Mode uses, which it owns instead of the player's single item. */
    actual val shuffled: Boolean
        get() = if (sharedQueueActive) sharedShuffle else exoPlayer?.shuffleModeEnabled == true

    actual val repeatMode: Int
        get() {
            if (sharedQueueActive) return sharedRepeat
            return exoPlayer?.repeatMode ?: Player.REPEAT_MODE_OFF
        }

    /**
     * Plays [info]. A negative [startPositionMs] resumes from the saved position (if any).
     */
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
        val player = obtainPlayer(context)
        ensureService()
        if (request.url != transientRetryUrl || (!refreshingExpiredLinks && info !== _nowPlaying.value?.plan?.info)) {
            retryJob?.cancel()
            retryJob = null
            transientRetries = 0
            transientRetryUrl = request.url
        }
        // A shared queue is one player item at a time, so Play Mode owns order and repeat.
        if (audioMode) {
            player.repeatMode = Player.REPEAT_MODE_OFF
            player.shuffleModeEnabled = false
        }
        val host = VideoPage.host
        // Watching something that isn't in the queue means the user left it.
        if (queue.none { it.url == request.url }) {
            queue = emptyList()
            queueSource = emptyList()
            sharedInfos = emptyMap()
            sharedQueueActive = false
            audioMode = false
        }
        loadJob?.cancel()
        subtitleJob?.cancel()
        subtitleJob = null
        if (request.url != _nowPlaying.value?.request?.url) {
            cachedSubtitle = null
        }
        _activeSubtitle.value = null
        lazyLoadJob?.cancel()
        lazyLoadJob = null
        _failure.value = null
        markedViewed = false
        // Reset the refusal budget on every fresh playback; keep counting during recovery retries
        // so a broken video walks through fallback clients without looping forever.
        if (!refreshingExpiredLinks) {
            mediaRefusalRetries = 0
        }
        mediaRefusalRetryInFlight = false

        val preferences = selectionPreferences()
        val builder = requireNotNull(sourceBuilder)
        loadJob = scope.launch {
            // Choosing streams and building DASH manifests is CPU work; keep it off the main
            // thread, which is busy animating the page while a video opens.
            val prepared = withContext(Dispatchers.Default) {
                val plan = StreamSelector.select(
                    info = info,
                    preferences = preferences,
                    requestedQuality = requestedQuality,
                    audioOnly = audioMode,
                    requestedAudioTrackId = requestedAudioTrackId
                )
                if (!plan.isPlayable) return@withContext null
                val start = when {
                    startPositionMs >= 0 -> startPositionMs
                    plan.live != null -> C.TIME_UNSET
                    else -> runCatching { host.history.resumePositionMs(info) }.getOrNull() ?: 0L
                }
                val source = try {
                    builder.build(plan, metadataOf(plan.info, request), plan.info.url)
                } catch (e: Exception) {
                    Log.e(TAG, "Could not build a source for ${plan.info.url}", e)
                    return@withContext PreparedSource(plan, start, null, e)
                }
                PreparedSource(plan, start, source, null)
            }
            if (prepared == null) {
                if (info.serviceId == ServiceList.YouTube.serviceId &&
                    !mediaRefusalRetryInFlight &&
                    mediaRefusalRetries < MAX_YOUTUBE_REFUSAL_RETRIES
                ) {
                    val candidateUrls = buildList {
                        info.videoStreams.firstOrNull { it.isUrl }?.content?.let(::add)
                        info.videoOnlyStreams.firstOrNull { it.isUrl }?.content?.let(::add)
                        info.audioStreams.firstOrNull { it.isUrl }?.content?.let(::add)
                        info.hlsUrl?.takeIf { it.isNotEmpty() }?.let(::add)
                    }
                    val reported = YoutubePlaybackRecovery.reportFailure(
                        info.id,
                        candidateUrls.firstOrNull().orEmpty(),
                        candidateUrls
                    )
                    if (reported) {
                        mediaRefusalRetries++
                        mediaRefusalRetryInFlight = true
                        runCatching {
                            StreamRepository.load(info.serviceId, request.url, forceRefresh = true)
                        }.onSuccess { fresh ->
                            if (!isActive || exoPlayer !== player) return@onSuccess
                            play(
                                context,
                                request,
                                fresh,
                                startPositionMs,
                                playWhenReady,
                                requestedQuality = null,
                                refreshingExpiredLinks = true,
                                requestedAudioTrackId = requestedAudioTrackId
                            )
                        }.onFailure {
                            if (!isActive || exoPlayer !== player) return@onFailure
                            mediaRefusalRetryInFlight = false
                            _failure.value = PlaybackFailure(request, it)
                        }
                        return@launch
                    }
                }
                _failure.value = PlaybackFailure(request, SourceBuildException("No playable streams"))
                return@launch
            }
            if (prepared.source == null) {
                _failure.value = PlaybackFailure(request, requireNotNull(prepared.error))
                return@launch
            }
            // Preparing a paused video must not shut down the background player.
            if (playWhenReady) host.onPlaybackStarting(context)
            setVideoTrackEnabled(!audioMode)
            setSource(player, request, prepared, playWhenReady)
            if (_captionsEnabled.value) {
                preferredSubtitle(prepared.plan)?.let { loadSubtitles(it, request.url) }
            }
        }
    }

    /** The result of the background part of [play]. */
    private class PreparedSource(
        val plan: PlaybackPlan,
        val startPositionMs: Long,
        val source: MediaSource?,
        val error: Exception?
    )

    private fun setSource(
        player: ExoPlayer,
        request: VideoRequest,
        prepared: PreparedSource,
        playWhenReady: Boolean
    ) {
        val source = requireNotNull(prepared.source)
        val startPositionMs = prepared.startPositionMs
        player.playWhenReady = playWhenReady
        _nowPlaying.value = NowPlaying(request, prepared.plan)
        pendingIndex = queueSource.indexOfFirst { it.url == request.url }.takeIf { it >= 0 }
            ?: pendingIndex
        publishSnapshot()
        if (startPositionMs == C.TIME_UNSET) {
            player.setMediaSource(source)
        } else {
            player.setMediaSource(source, startPositionMs)
        }
        player.prepare()
    }

    /** Switches to another entry of the quality menu (null: the default), keeping the position. */
    actual fun changeQuality(context: PlatformContext, label: String?) {
        val current = _nowPlaying.value ?: return
        val player = exoPlayer ?: return
        val chosenAudio = current.plan.selectedAudioTrackId?.takeIf { current.plan.audioChosenByUser }
        play(
            context = context,
            request = current.request,
            info = current.plan.info,
            startPositionMs = player.currentPosition,
            playWhenReady = player.playWhenReady,
            requestedQuality = label,
            requestedAudioTrackId = chosenAudio
        )
    }

    /** Switches to another audio track (null: the default), keeping quality and playback position. */
    actual fun changeAudioTrack(context: PlatformContext, trackId: String?) {
        val current = _nowPlaying.value ?: return
        val player = exoPlayer ?: return
        val chosenQuality = current.plan.selectedQuality?.takeIf { current.plan.qualityChosenByUser }
        play(
            context = context,
            request = current.request,
            info = current.plan.info,
            startPositionMs = player.currentPosition,
            playWhenReady = player.playWhenReady,
            requestedQuality = chosenQuality,
            requestedAudioTrackId = trackId
        )
    }

    actual fun setPlaybackSpeed(speed: Float) {
        VideoPage.host.preferences.playbackSpeed = speed
        exoPlayer?.setPlaybackSpeed(speed)
    }

    /** Shuffles the shared queue around the current item, matching the legacy queue behavior. */
    actual fun toggleShuffle() = setShuffleEnabled(!shuffled)

    actual fun setShuffleEnabled(enabled: Boolean) {
        if (!sharedQueueActive) {
            exoPlayer?.shuffleModeEnabled = enabled
            publishSnapshot()
            return
        }
        if (sharedShuffle == enabled) return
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

    /** Moves through the shared queue from media-button and notification controls. */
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
        } else if (sharedRepeat == Player.REPEAT_MODE_ALL) {
            if (delta > 0) visibleQueue.first() else visibleQueue.last()
        } else {
            if (delta < 0 && position == 0) {
                exoPlayer?.seekTo(0)
            }
            return
        }
        val sourceIndex = queueSource.indexOfFirst { it.url == target.url }
        if (sourceIndex >= 0) playSharedIndex(context, sourceIndex, true, reshuffle = false)
    }

    actual fun cycleRepeat() {
        if (!sharedQueueActive) {
            exoPlayer?.let {
                it.repeatMode = when (it.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
            }
            publishSnapshot()
            return
        }
        sharedRepeat = when (sharedRepeat) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        publishSnapshot()
    }

    actual fun setRepeatMode(mode: Int) {
        require(mode in Player.REPEAT_MODE_OFF..Player.REPEAT_MODE_ALL)
        if (sharedQueueActive) {
            sharedRepeat = mode
        } else {
            exoPlayer?.repeatMode = mode
        }
        _repeatModeFlow.value = repeatMode
        publishSnapshot()
    }

    actual fun setStableVolumeEnabled(enabled: Boolean) {
        _stableVolumeEnabled.value = enabled
        applyStableVolume(exoPlayer?.audioSessionId ?: C.AUDIO_SESSION_ID_UNSET)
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
            exoPlayer?.pause()
            _sleepTimerState.value = SleepTimerState()
        }
    }

    actual fun remainingSleepMinutes(): Int? {
        val end = _sleepTimerState.value.endTimeMs ?: return null
        val remainingMs = (end - System.currentTimeMillis()).coerceAtLeast(0L)
        return ((remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
    }

    private fun releaseAudioEffects() {
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { dynamicsProcessing?.release() }
            dynamicsProcessing = null
        }
    }

    private fun applyStableVolume(audioSessionId: Int) {
        releaseAudioEffects()
        if (!_stableVolumeEnabled.value || audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == 0) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val applied = runCatching {
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    false,
                    0,
                    true,
                    1,
                    false,
                    0,
                    true
                ).build()
                val mbcBand = DynamicsProcessing.MbcBand(
                    true,
                    20_000f,
                    12f,
                    1.2f,
                    0.8f,
                    2.5f,
                    -22f,
                    6f,
                    6f,
                    -65f,
                    1f
                )
                config.setMbcBandAllChannelsTo(0, mbcBand)
                config.setLimiterAllChannelsTo(
                    DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 4f, -1.5f, 3f)
                )
                DynamicsProcessing(0, audioSessionId, config).apply { enabled = true }
            }.getOrNull()
            if (applied != null) {
                dynamicsProcessing = applied
                return
            }
        }
        loudnessEnhancer = runCatching {
            LoudnessEnhancer(audioSessionId).apply {
                setTargetGain(400)
                enabled = true
            }
        }.getOrNull()
    }

    actual fun setCaptionsEnabled(enabled: Boolean, context: PlatformContext) {
        VideoPage.host.preferences.captionsEnabled = enabled
        _captionsEnabled.value = enabled
        if (!enabled) {
            subtitleJob?.cancel()
            subtitleJob = null
            _activeSubtitle.value = null
        } else {
            val current = _nowPlaying.value ?: return
            preferredSubtitle(current.plan)?.let { loadSubtitles(it, current.request.url) }
        }
    }

    /**
     * Fetches and parses [subtitle] off the player thread so toggling CC shows or hides captions in
     * Compose without rebuilding the MediaSource or reselecting ExoPlayer text tracks.
     */
    private fun loadSubtitles(subtitle: SubtitlesStream, videoUrl: String) {
        subtitleJob?.cancel()
        cachedSubtitle?.takeIf { it.first == subtitle.content }?.second?.let {
            _activeSubtitle.value = it
            return
        }
        val mimeType = subtitle.format?.mimeType ?: return
        val format = Format.Builder()
            .setId("${subtitle.languageTag}:${subtitle.isAutoGenerated}")
            .setSampleMimeType(mimeType)
            .setLanguage(subtitle.languageTag)
            .build()
        val parserFactory = DefaultSubtitleParserFactory()
        if (!parserFactory.supportsFormat(format)) return
        subtitleJob = scope.launch {
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder()
                        .url(subtitle.content)
                        .header("User-Agent", VideoPage.host.userAgent)
                        .build()
                    val bytes = VideoPage.host.httpClient.newCall(req).execute().use { response ->
                        if (!response.isSuccessful) return@runCatching null
                        response.body.bytes()
                    }
                    parserFactory.create(format).parseToLegacySubtitle(bytes, 0, bytes.size)
                }.getOrNull()
            }
            if (_captionsEnabled.value && _nowPlaying.value?.request?.url == videoUrl) {
                if (parsed != null) {
                    cachedSubtitle = subtitle.content to parsed
                }
                _activeSubtitle.value = parsed
            }
        }
    }

    /** The device language first, real captions before auto-generated ones, then English. */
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

    /** While nothing shows the video (page in background), skip decoding it. */
    actual fun setVideoTrackEnabled(enabled: Boolean) {
        val player = exoPlayer ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
            .build()
    }

    /** Stops playback and frees the player and the session service. */
    actual fun release() {
        loadJob?.cancel()
        subtitleJob?.cancel()
        subtitleJob = null
        cachedSubtitle = null
        _activeSubtitle.value = null
        retryJob?.cancel()
        retryJob = null
        transientRetries = 0
        transientRetryUrl = null
        lazyLoadJob?.cancel()
        lazyLoadJob = null
        progressJob?.cancel()
        saveProgress()
        queue = emptyList()
        queueSource = emptyList()
        sharedInfos = emptyMap()
        sharedQueueActive = false
        audioMode = false
        popupOverlayVisible = false
        org.cleanpipe.videopage.VideoPopup.onEngineReleased()
        sharedQueueTitle = null
        sharedShuffle = false
        sharedRepeat = Player.REPEAT_MODE_OFF
        _repeatModeFlow.value = PlaybackConsts.REPEAT_MODE_OFF
        setSleepTimer(SleepTimerOption.OFF)
        releaseAudioEffects()
        exoPlayer?.let {
            it.removeListener(listener)
            it.release()
        }
        exoPlayer = null
        sourceBuilder = null
        _rawPlayer.value = null
        _player.value = null
        _nowPlaying.value = null
        _failure.value = null
        publishSnapshot()
        activeService = null
        if (serviceStarted) {
            serviceStarted = false
            appContext?.let { it.stopService(Intent(it, PlaybackService::class.java)) }
        }
    }

    actual fun clearFailure() {
        _failure.value = null
    }

    private fun handleError(error: PlaybackException) {
        val player = exoPlayer ?: return
        val current = _nowPlaying.value ?: return
        val context = appContext ?: return

        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            player.seekToDefaultPosition()
            player.prepare()
            return
        }
        // Stream links expire after a few hours; fetch fresh ones once and continue.
        val httpCode = generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()?.responseCode
        val parsingRejected = error.errorCode in setOf(
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
        )
        val safariRejected = httpCode in setOf(401, 403, 404, 410) || parsingRejected
        val info = current.plan.info
        if (safariRejected && !mediaRefusalRetryInFlight &&
            mediaRefusalRetries < MAX_YOUTUBE_REFUSAL_RETRIES &&
            info.serviceId == ServiceList.YouTube.serviceId &&
            info.videoStreams.any(YoutubeSafariHls::isStream) &&
            YoutubeSafariHls.reportPlaybackFailure(info.id)
        ) {
            val position = player.currentPosition
            val playWhenReady = player.playWhenReady
            mediaRefusalRetries++
            mediaRefusalRetryInFlight = true
            player.stop()
            scope.launch {
                runCatching {
                    StreamRepository.load(info.serviceId, current.request.url, forceRefresh = true)
                }.onSuccess { fresh ->
                    // Navigation or a quality change must not be undone by this earlier request.
                    if (_nowPlaying.value !== current || exoPlayer !== player) return@onSuccess
                    play(
                        context, current.request, fresh, position, playWhenReady,
                        requestedQuality = null, refreshingExpiredLinks = true,
                        requestedAudioTrackId = current.plan.selectedAudioTrackId.takeIf {
                            current.plan.audioChosenByUser
                        }
                    )
                }.onFailure {
                    if (_nowPlaying.value === current && exoPlayer === player) {
                        mediaRefusalRetryInFlight = false
                        _failure.value = PlaybackFailure(current.request, it)
                    }
                }
            }
            return
        }
        val isYoutube = info.serviceId == ServiceList.YouTube.serviceId
        val maxRefusalRetries = if (isYoutube) MAX_YOUTUBE_REFUSAL_RETRIES else 1
        val mediaRejected = if (isYoutube) {
            httpCode in setOf(400, 401, 403, 404, 410) || parsingRejected
        } else {
            httpCode == 403 || httpCode == 410
        }
        if (mediaRejected && !mediaRefusalRetryInFlight &&
            mediaRefusalRetries < maxRefusalRetries
        ) {
            val shouldRetry = if (isYoutube) {
                val refusal = generateSequence<Throwable>(error) { it.cause }
                    .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                    .firstOrNull()
                val fallbackUrls = listOfNotNull(
                    current.plan.video?.content,
                    current.plan.audio?.content,
                    current.plan.live?.url
                )
                YoutubePlaybackRecovery.reportFailure(
                    info.id,
                    refusal?.dataSpec?.uri?.toString().orEmpty(),
                    fallbackUrls
                ) || mediaRefusalRetries == 0
            } else {
                true
            }
            if (shouldRetry) {
                val position = player.currentPosition
                val playWhenReady = player.playWhenReady
                // Reserve this retry before launching; merged video/audio tracks can fail together.
                mediaRefusalRetries++
                mediaRefusalRetryInFlight = true
                player.stop()
                scope.launch {
                    runCatching {
                        StreamRepository.load(
                            info.serviceId,
                            current.request.url,
                            forceRefresh = true
                        )
                    }.onSuccess { fresh ->
                        if (_nowPlaying.value !== current || exoPlayer !== player) return@onSuccess
                        play(
                            context,
                            current.request,
                            fresh,
                            position,
                            playWhenReady = playWhenReady,
                            requestedQuality = current.plan.selectedQuality.takeIf {
                                current.plan.qualityChosenByUser && !isYoutube
                            },
                            refreshingExpiredLinks = true,
                            requestedAudioTrackId = current.plan.selectedAudioTrackId.takeIf {
                                current.plan.audioChosenByUser
                            }
                        )
                    }.onFailure {
                        if (_nowPlaying.value === current && exoPlayer === player) {
                            mediaRefusalRetryInFlight = false
                            _failure.value = PlaybackFailure(current.request, it)
                        }
                    }
                }
                return
            }
        }
        // Ordinary I/O failures (timeout, reset, EOF) are usually transient. Retry the same
        // item from its last position a bounded number of times before giving up. Invalid HTTP
        // responses have their own recovery paths above and must not be retried here.
        val causes = generateSequence<Throwable>(error) { it.cause }.toList()
        val transientIo = causes.any { it is java.io.IOException } &&
            causes.none { it is HttpDataSource.InvalidResponseCodeException }
        if (transientIo && transientRetries < MAX_TRANSIENT_RETRIES &&
            _nowPlaying.value === current && exoPlayer === player
        ) {
            transientRetries++
            val position = player.currentPosition
            val playWhenReady = player.playWhenReady
            val refreshingExpiredLinks = mediaRefusalRetries > 0
            retryJob?.cancel()
            retryJob = scope.launch {
                delay(250L * transientRetries)
                // Navigation, a quality change or a new item supersedes this retry.
                if (_nowPlaying.value !== current || exoPlayer !== player) return@launch
                play(
                    context,
                    current.request,
                    current.plan.info,
                    position,
                    playWhenReady,
                    requestedQuality = current.plan.selectedQuality.takeIf {
                        current.plan.qualityChosenByUser
                    },
                    refreshingExpiredLinks = refreshingExpiredLinks,
                    requestedAudioTrackId = current.plan.selectedAudioTrackId.takeIf {
                        current.plan.audioChosenByUser
                    }
                )
            }
            return
        }
        _failure.value = PlaybackFailure(current.request, error)
    }

    actual fun setAudioOnly(audioOnly: Boolean) {
        audioMode = audioOnly
        setVideoTrackEnabled(!audioOnly)
        publishSnapshot()
        if (audioOnly && exoPlayer?.isPlaying == true) {
            markedViewed = false
            markViewedOnce()
        }
    }

    actual fun onOverlayVisibilityChanged(visible: Boolean) {
        pageOverlayVisible = visible
        setVideoTrackEnabled((pageOverlayVisible || popupOverlayVisible) && !audioMode)
    }

    /** Keeps video decoding active while the floating popup overlay is visible. */
    fun onPopupVisibilityChanged(visible: Boolean, context: Context? = null) {
        popupOverlayVisible = visible
        if (!visible) {
            setVideoTrackEnabled(pageOverlayVisible && !audioMode)
            return
        }
        val wasAudioOnly = audioMode
        // Rebuilding the item as video must preserve the user's play/pause state: switching from a
        // paused Play Mode queue must not unexpectedly start playback.
        val wasPlaying = exoPlayer?.playWhenReady ?: true
        if (wasAudioOnly) {
            audioMode = false
            sharedQueueActive = false
            publishSnapshot()
        }
        val current = _nowPlaying.value
        val activeContext = context?.applicationContext ?: appContext
        if (current != null && activeContext != null &&
            (wasAudioOnly || current.plan.video == null) &&
            (current.plan.info.videoStreams.isNotEmpty() || current.plan.info.videoOnlyStreams.isNotEmpty())
        ) {
            val pos = exoPlayer?.currentPosition?.takeIf { it >= 0 } ?: -1L
            play(
                context = activeContext,
                request = current.request,
                info = current.plan.info,
                startPositionMs = pos,
                playWhenReady = wasPlaying,
                requestedQuality = current.plan.selectedQuality.takeIf { current.plan.qualityChosenByUser }
            )
            return
        }
        setVideoTrackEnabled(true)
    }

    /** Plays [requests] starting at [startIndex] directly (used by the floating popup). */
    fun playQueueDirect(
        context: Context,
        requests: List<VideoRequest>,
        startIndex: Int = 0,
        onFailure: ((Throwable) -> Unit)? = null
    ) {
        if (requests.isEmpty()) return
        val bounded = startIndex.coerceIn(requests.indices)
        val first = requests[bounded]
        queue = requests
        queueSource = emptyList()
        sharedInfos = emptyMap()
        sharedQueueActive = false
        audioMode = false
        obtainPlayer(context)
        publishSnapshot()
        loadJob?.cancel()
        lazyLoadJob?.cancel()
        lazyLoadJob = null
        loadJob = scope.launch {
            val loaded = runCatching { StreamRepository.load(first.serviceId, first.url) }
                .onFailure { err ->
                    Log.w(TAG, "Could not load popup video ${first.url}", err)
                    _failure.value = PlaybackFailure(first, err)
                    onFailure?.invoke(err)
                }
                .getOrNull() ?: return@launch
            play(
                context = context,
                request = first,
                info = loaded,
                startPositionMs = first.startPositionMs,
                playWhenReady = true
            )
        }
    }

    /** Starts a shared audio queue without requiring a video-page overlay. */
    fun playSharedQueue(
        context: Context,
        requests: List<VideoRequest>,
        infos: List<StreamInfo>,
        startIndex: Int,
        audio: Boolean,
    ) {
        require(requests.size == infos.size && requests.isNotEmpty())
        val boundedIndex = startIndex.coerceIn(requests.indices)
        val resumePositionMs = if (_nowPlaying.value?.request?.url == requests[boundedIndex].url &&
            !isLive()
        ) {
            exoPlayer?.currentPosition?.takeIf { it >= 0 } ?: -1L
        } else {
            -1L
        }
        sharedQueueActive = true
        queueSource = requests
        queue = emptyList()
        sharedQueueTitle = null
        sharedShuffle = false
        sharedRepeat = Player.REPEAT_MODE_OFF
        _repeatModeFlow.value = PlaybackConsts.REPEAT_MODE_OFF
        setSleepTimer(SleepTimerOption.OFF)
        releaseAudioEffects()
        pendingIndex = boundedIndex
        sharedInfos = infos.associateBy { it.url }
        audioMode = audio
        if (audio && PageController.mode.value != PageMode.HIDDEN) {
            PageController.close()
        }
        publishSnapshot()
        playSharedIndex(context, pendingIndex, true, resumePositionMs)
    }

    /**
     * Restores a saved audio queue from preview metadata. Only the selected stream is fetched now;
     * the rest are loaded when playback reaches them.
     */
    fun playSharedQueueLazy(
        context: Context,
        requests: List<VideoRequest>,
        startIndex: Int,
        startPositionMs: Long,
        playWhenReady: Boolean,
        queueTitle: String? = null,
    ) {
        if (requests.isEmpty()) return
        lazyLoadJob?.cancel()
        lazyLoadJob = null
        sharedQueueActive = true
        queueSource = requests
        sharedQueueTitle = queueTitle
        sharedShuffle = false
        sharedRepeat = Player.REPEAT_MODE_OFF
        _repeatModeFlow.value = PlaybackConsts.REPEAT_MODE_OFF
        setSleepTimer(SleepTimerOption.OFF)
        releaseAudioEffects()
        pendingIndex = startIndex.coerceIn(requests.indices)
        queue = emptyList()
        sharedInfos = emptyMap()
        audioMode = true
        if (PageController.mode.value != PageMode.HIDDEN) {
            PageController.close()
        }
        // The UI can show the restored queue while the selected stream is still loading.
        publishSnapshot()
        playSharedIndex(context, pendingIndex, playWhenReady, startPositionMs)
    }

    private fun playSharedIndex(
        context: Context,
        index: Int,
        playWhenReady: Boolean,
        startPositionMs: Long = -1,
        reshuffle: Boolean = false,
    ) {
        if (!sharedQueueActive || index !in queueSource.indices) return
        appContext = context.applicationContext
        pendingIndex = index
        // Never rotate or re-shuffle an active shuffled queue on normal track changes,
        // so Previous/Next and auto-advance step cleanly without infinite shuffle loops.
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
        val player = exoPlayer
        val recoverPosition = startPositionMs >= 0 || currentRequest()?.url != request.url ||
            player?.playbackState != Player.STATE_IDLE || isLive()
        val position = if (recoverPosition) startPositionMs else player.currentPosition
        val refreshFailedSource = player?.playbackState == Player.STATE_IDLE && _failure.value != null
        val info = if (refreshFailedSource) null else sharedInfos[request.url]
        queue = orderedRequests
        publishSnapshot()
        if (info != null) {
            play(context, request, info, position, playWhenReady)
            return
        }
        lazyLoadJob?.cancel()
        lazyLoadJob = scope.launch {
            val loaded = runCatching {
                StreamRepository.load(request.serviceId, request.url, forceRefresh = refreshFailedSource)
            }
                .onFailure { Log.w(TAG, "Could not load ${request.url}", it) }
                .getOrNull()
            if (!sharedQueueActive || queueSource.getOrNull(index)?.url != request.url) {
                return@launch
            }
            lazyLoadJob = null
            if (loaded == null) {
                _failure.value = PlaybackFailure(
                    request,
                    SourceBuildException("Could not load the queued stream"),
                )
                // A missing item means the queue changed while loading: do not replay it from the
                // beginning, just stop advancing.
                val failedIndex = orderedRequests.indexOfFirst { it.url == request.url }
                playFromQueue(
                    context,
                    if (failedIndex >= 0) failedIndex + 1 else orderedRequests.size
                )
                return@launch
            }
            sharedInfos = sharedInfos + (loaded.url to loaded)
            play(context, request, loaded, position, playWhenReady)
        }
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

    fun enqueueShared(request: VideoRequest, info: StreamInfo): Boolean {
        if (!audioMode || queueSource.isEmpty()) return false
        if (queueSource.none { it.url == request.url }) {
            sharedInfos = sharedInfos + (info.url to info)
        }
        return enqueueShared(listOf(request))
    }

    /** Adds metadata-only entries; their stream info is fetched when playback reaches them. */
    fun enqueueShared(requests: List<VideoRequest>, next: Boolean = false): Boolean {
        if (!audioMode || queueSource.isEmpty()) return false
        val additions = requests.filter { request ->
            queueSource.none { it.url == request.url }
        }
        if (additions.isEmpty()) return true
        val originalQueue = queueSource
        val currentUrl = _nowPlaying.value?.request?.url
        val currentSourcePosition = originalQueue.indexOfFirst { it.url == currentUrl }
        queueSource = if (next) {
            val insertAt = if (currentSourcePosition >= 0) currentSourcePosition + 1 else {
                originalQueue.size
            }
            originalQueue.toMutableList().apply { addAll(insertAt, additions) }
        } else {
            originalQueue + additions
        }
        if (sharedShuffle) {
            // Keep the original order for unshuffle; only append to the visible shuffled order.
            queue = queue + additions
        } else {
            queue = queueSource
        }
        publishSnapshot()
        return true
    }

    /**
     * Replaces all upcoming tracks after the currently playing item while keeping the current
     * stream playing uninterrupted, optionally updating the queue title (used by Play Mode Radio).
     */
    fun replaceUpcomingShared(requests: List<VideoRequest>, queueTitle: String? = null): Boolean {
        if (!audioMode || queueSource.isEmpty()) return false
        val visible = if (sharedShuffle && queue.isNotEmpty()) queue else queueSource
        val currentUrl = _nowPlaying.value?.request?.url
            ?: visible.getOrNull(pendingIndex)?.url
            ?: queueSource.getOrNull(pendingIndex)?.url
        val currentVisibleIndex = visible.indexOfFirst { it.url == currentUrl }.takeIf { it >= 0 } ?: 0
        val kept = visible.take(currentVisibleIndex + 1)
        val keptUrls = kept.mapTo(HashSet()) { it.url }
        val additions = requests.filter { keptUrls.add(it.url) }
        val updated = kept + additions
        sharedShuffle = false
        queueSource = updated
        queue = updated
        pendingIndex = currentVisibleIndex
        if (queueTitle != null) {
            sharedQueueTitle = queueTitle
        }
        publishSnapshot()
        return true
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
                    playSharedIndex(
                        context = context,
                        index = nextSourceIndex,
                        playWhenReady = true,
                        reshuffle = false,
                    )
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

    private fun publishSnapshot() {
        val currentUrl = _nowPlaying.value?.request?.url
        val visibleQueue = if (sharedQueueActive) {
            if (sharedShuffle && queue.isNotEmpty()) queue else queueSource
        } else {
            queue
        }
        val match = if (currentUrl == null) {
            -1
        } else {
            visibleQueue.indexOfFirst { it.url == currentUrl }
        }
        val index = if (match >= 0) {
            match
        } else if (sharedQueueActive && sharedShuffle && queue.isNotEmpty()) {
            val pendingUrl = queueSource.getOrNull(pendingIndex)?.url
            visibleQueue.indexOfFirst { it.url == pendingUrl }.coerceAtLeast(0)
        } else {
            pendingIndex
        }
        _publicSnapshot.value = VideoPagePlayback.Snapshot(
            items = visibleQueue.map { request ->
                VideoPagePlayback.QueueItem(
                    request.serviceId,
                    request.url,
                    request.title.orEmpty(),
                    request.uploaderName.orEmpty(),
                    request.thumbnailUrl,
                    request.durationSeconds,
                    request.uploaderUrl,
                    request.uploaderAvatarUrl,
                )
            },
            index = index.coerceIn(0, maxOf(0, visibleQueue.lastIndex)),
            audioMode = audioMode,
            queueTitle = sharedQueueTitle,
            shuffled = shuffled,
            repeatMode = repeatMode,
        )
        _repeatModeFlow.value = repeatMode
    }

    /** Plays [requests] in order once the video page opens the first one. */
    actual fun setQueue(requests: List<VideoRequest>) {
        queue = requests
    }

    /**
     * Adds [request] after the last queued video. Returns false when nothing is playing, so the
     * caller should open the video instead.
     */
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
                sharedRepeat == Player.REPEAT_MODE_ONE -> {
                    exoPlayer?.seekTo(0)
                    exoPlayer?.play()
                }
                position >= 0 && position + 1 < visibleQueue.size -> {
                    playFromQueue(context, position + 1)
                }
                sharedRepeat == Player.REPEAT_MODE_ALL && visibleQueue.isNotEmpty() -> {
                    if (visibleQueue.size == 1) {
                        exoPlayer?.seekTo(0)
                        exoPlayer?.play()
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
                .onFailure { Log.w(TAG, "Could not load the next video", it) }
        }
    }

    /** Plays the queued video at [index], skipping any that fail to load; stops at the end. */
    private fun playFromQueue(context: Context, index: Int) {
        val snapshot = if (sharedQueueActive && sharedShuffle) queue else {
            if (sharedQueueActive) queueSource else queue
        }
        scope.launch {
            for (next in snapshot.drop(index)) {
                val info = runCatching {
                    sharedInfos[next.url] ?: StreamRepository.load(next.serviceId, next.url)
                }.onFailure { Log.w(TAG, "Skipping queued video ${next.url}", it) }
                    .getOrNull() ?: continue
                // The user may have started something else while this one loaded.
                if (sharedQueueActive) {
                    val visible = if (sharedShuffle) queue else queueSource
                    if (visible !== snapshot || visible.indexOfFirst { it.url == next.url } < 0) {
                        return@launch
                    }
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
        val player = exoPlayer ?: return
        val current = _nowPlaying.value ?: return
        if (current.plan.live != null) return
        val position = if (player.playbackState == Player.STATE_ENDED) player.duration else player.currentPosition
        val info = current.plan.info
        scope.launch {
            runCatching { VideoPage.host.history.saveProgress(info, position) }
                .onFailure { Log.w(TAG, "Could not save progress", it) }
        }
    }

    private fun markViewedOnce() {
        if (markedViewed) return
        markedViewed = true
        val info = _nowPlaying.value?.plan?.info ?: return
        val inPlayMode = audioMode
        scope.launch {
            runCatching { VideoPage.host.history.markViewed(info, inPlayMode = inPlayMode) }
                .onFailure { Log.w(TAG, "Could not record the view", it) }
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
            showHigherResolutions = preferences.showHigherResolutions,
            preferOriginalAudio = preferences.preferOriginalAudio,
            preferDescriptiveAudio = preferences.preferDescriptiveAudio
        )
    }

    private fun metadataOf(info: StreamInfo, request: VideoRequest): MediaMetadata = MediaMetadata.Builder()
        .setTitle(info.name.ifEmpty { request.title })
        .setArtist(info.uploaderName.ifEmpty { request.uploaderName })
        .setArtworkUri((Images.best(info.thumbnails) ?: request.thumbnailUrl)?.let(Uri::parse))
        .build()
}
