package org.cleanpipe.videopage.playback

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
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
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.VideoRequest
import org.cleanpipe.videopage.data.Images
import org.cleanpipe.videopage.data.StreamRepository
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.services.youtube.YoutubePlaybackRecovery
import org.schabi.newpipe.extractor.services.youtube.YoutubeSafariHls
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.SubtitlesStream

/** What the engine is playing right now. */
internal data class NowPlaying(val request: VideoRequest, val plan: PlaybackPlan)

/** A playback failure the page should show. */
internal data class PlaybackFailure(val request: VideoRequest, val error: Throwable)

/**
 * The one place that owns the ExoPlayer instance. The page drives it directly (same process);
 * [PlaybackService] shares it with the system through a media session, which gives background
 * playback, the notification and lock-screen controls.
 */
@OptIn(UnstableApi::class)
internal object PlaybackEngine {
    private const val TAG = "PlaybackEngine"
    private const val PROGRESS_SAVE_INTERVAL_MS = 5_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var exoPlayer: ExoPlayer? = null
    private var sourceBuilder: MediaSourceBuilder? = null
    private var appContext: Context? = null

    private val _player = MutableStateFlow<Player?>(null)
    val player: StateFlow<Player?> = _player.asStateFlow()

    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()

    private val _failure = MutableStateFlow<PlaybackFailure?>(null)
    val failure: StateFlow<PlaybackFailure?> = _failure.asStateFlow()

    private val _captionsEnabled = MutableStateFlow(false)
    val captionsEnabled: StateFlow<Boolean> = _captionsEnabled.asStateFlow()

    /**
     * Videos to play one after another (a playlist's "Play all", or videos added to the queue).
     * Empty when the user is just watching one video; autoplay then picks the next one.
     */
    private var queue: List<VideoRequest> = emptyList()

    private var serviceStarted = false
    private var loadJob: Job? = null
    private var progressJob: Job? = null
    private var markedViewed = false
    private var retriedExpiredLinks = false

    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // Resuming a prepared video from the page or notification also hands over playback.
            if (playWhenReady && VideoPage.host.isBackgroundPlaybackActive()) {
                appContext?.let { VideoPage.host.onPlaybackStarting(it) }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                markViewedOnce()
                startSavingProgress()
            } else {
                progressJob?.cancel()
                saveProgress()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                saveProgress()
                maybePlayNext()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            if (_captionsEnabled.value) applyCaptions()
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
                // Start as soon as a second is buffered: opening a video should feel instant.
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(15_000, 50_000, 1_000, 2_500)
                    .build()
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(host.preferences.seekStepMs)
            .setSeekForwardIncrementMs(host.preferences.seekStepMs)
            .build()
        player.addListener(listener)
        player.setPlaybackSpeed(host.preferences.playbackSpeed)
        _captionsEnabled.value = host.preferences.captionsEnabled
        applyCaptions(player)

        exoPlayer = player
        sourceBuilder = MediaSourceBuilder(app, host.httpClient, host.userAgent)
        _player.value = player
        return player
    }

    /**
     * Builds the player ahead of time (call when the app is idle), so the first video opens
     * without the cost of creating it.
     */
    fun warmUp(context: Context) {
        obtainPlayer(context)
    }

    /** The session service shows the notification and keeps playing in the background. */
    private fun ensureService() {
        if (serviceStarted) return
        val app = appContext ?: return
        serviceStarted = true
        app.startService(Intent(app, PlaybackService::class.java))
    }

    /** The player if it exists, without creating one. */
    fun existingPlayer(): ExoPlayer? = exoPlayer

    /** Whether a video is loading, playing or paused, as opposed to a player only warmed up. */
    val isInUse: Boolean
        get() = _nowPlaying.value != null || loadJob?.isActive == true

    /**
     * Plays [info]. A negative [startPositionMs] resumes from the saved position (if any).
     */
    fun play(
        context: Context,
        request: VideoRequest,
        info: StreamInfo,
        startPositionMs: Long,
        playWhenReady: Boolean,
        requestedQuality: String? = null,
        refreshingExpiredLinks: Boolean = false
    ) {
        val player = obtainPlayer(context)
        ensureService()
        val host = VideoPage.host
        // Watching something that isn't in the queue means the user left it.
        if (queue.none { it.url == request.url }) queue = emptyList()
        loadJob?.cancel()
        _failure.value = null
        markedViewed = false
        // Fresh links are only fetched once per video, so a broken stream can't loop forever.
        retriedExpiredLinks = refreshingExpiredLinks

        val preferences = selectionPreferences()
        val captionsOn = _captionsEnabled.value
        val builder = requireNotNull(sourceBuilder)
        loadJob = scope.launch {
            // Choosing streams and building DASH manifests is CPU work; keep it off the main
            // thread, which is busy animating the page while a video opens.
            val prepared = withContext(Dispatchers.Default) {
                val plan = StreamSelector.select(info, preferences, requestedQuality)
                if (!plan.isPlayable) return@withContext null
                val start = when {
                    startPositionMs >= 0 -> startPositionMs
                    plan.live != null -> C.TIME_UNSET
                    else -> runCatching { host.history.resumePositionMs(info) }.getOrNull() ?: 0L
                }
                val subtitles = if (captionsOn) listOfNotNull(preferredSubtitle(plan)) else emptyList()
                val source = try {
                    builder.build(plan, metadataOf(plan.info, request), plan.info.url, subtitles)
                } catch (e: Exception) {
                    Log.e(TAG, "Could not build a source for ${plan.info.url}", e)
                    return@withContext PreparedSource(plan, start, null, e)
                }
                PreparedSource(plan, start, source, null)
            }
            if (prepared == null) {
                _failure.value = PlaybackFailure(request, SourceBuildException("No playable streams"))
                return@launch
            }
            if (prepared.source == null) {
                _failure.value = PlaybackFailure(request, requireNotNull(prepared.error))
                return@launch
            }
            // Preparing a paused video must not shut down the background player.
            if (playWhenReady) host.onPlaybackStarting(context)
            setSource(player, request, prepared, playWhenReady)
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
        _nowPlaying.value = NowPlaying(request, prepared.plan)
        if (startPositionMs == C.TIME_UNSET) {
            player.setMediaSource(source)
        } else {
            player.setMediaSource(source, startPositionMs)
        }
        player.playWhenReady = playWhenReady
        player.prepare()
    }

    /** Switches to another entry of the quality menu (null: the default), keeping the position. */
    fun changeQuality(context: Context, label: String?) {
        val current = _nowPlaying.value ?: return
        val player = exoPlayer ?: return
        play(context, current.request, current.plan.info, player.currentPosition, player.playWhenReady, label)
    }

    fun setPlaybackSpeed(speed: Float) {
        VideoPage.host.preferences.playbackSpeed = speed
        exoPlayer?.setPlaybackSpeed(speed)
    }

    fun setCaptionsEnabled(enabled: Boolean, context: Context) {
        VideoPage.host.preferences.captionsEnabled = enabled
        _captionsEnabled.value = enabled
        val player = exoPlayer
        val current = _nowPlaying.value
        val hasTextTrack = player?.currentTracks?.groups?.any { it.type == C.TRACK_TYPE_TEXT } == true
        if (enabled && !hasTextTrack && player != null && current != null && current.plan.subtitles.isNotEmpty()) {
            // The subtitle track isn't attached yet: rebuild the source where we are.
            play(
                context,
                current.request,
                current.plan.info,
                player.currentPosition,
                player.playWhenReady,
                current.plan.selectedQuality.takeIf { current.plan.qualityChosenByUser }
            )
        } else {
            applyCaptions()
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
    fun setVideoTrackEnabled(enabled: Boolean) {
        val player = exoPlayer ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
            .build()
    }

    /** Stops playback and frees the player and the session service. */
    fun release() {
        loadJob?.cancel()
        progressJob?.cancel()
        saveProgress()
        queue = emptyList()
        exoPlayer?.let {
            it.removeListener(listener)
            it.release()
        }
        exoPlayer = null
        sourceBuilder = null
        _player.value = null
        _nowPlaying.value = null
        _failure.value = null
        if (serviceStarted) {
            serviceStarted = false
            appContext?.let { it.stopService(Intent(it, PlaybackService::class.java)) }
        }
    }

    fun clearFailure() {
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
        val safariRejected = httpCode in setOf(401, 403, 404, 410) || error.errorCode in setOf(
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
        )
        val info = current.plan.info
        if (safariRejected && info.serviceId == ServiceList.YouTube.serviceId &&
            info.videoStreams.any(YoutubeSafariHls::isStream) &&
            YoutubeSafariHls.reportPlaybackFailure(info.id)
        ) {
            val position = player.currentPosition
            val playWhenReady = player.playWhenReady
            retriedExpiredLinks = true
            player.stop()
            scope.launch {
                runCatching {
                    StreamRepository.load(info.serviceId, current.request.url, forceRefresh = true)
                }.onSuccess { fresh ->
                    // Navigation or a quality change must not be undone by this earlier request.
                    if (_nowPlaying.value !== current || exoPlayer !== player) return@onSuccess
                    play(
                        context, current.request, fresh, position, playWhenReady,
                        requestedQuality = null, refreshingExpiredLinks = true
                    )
                }.onFailure {
                    if (_nowPlaying.value === current && exoPlayer === player) {
                        _failure.value = PlaybackFailure(current.request, it)
                    }
                }
            }
            return
        }
        if ((httpCode == 403 || httpCode == 410) && !retriedExpiredLinks) {
            val position = player.currentPosition
            val playWhenReady = player.playWhenReady
            // Reserve the single retry before launching; multiple errors can arrive together.
            retriedExpiredLinks = true
            if (info.serviceId == ServiceList.YouTube.serviceId) {
                val refusal = generateSequence<Throwable>(error) { it.cause }
                    .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                    .firstOrNull()
                if (refusal != null) {
                    YoutubePlaybackRecovery.reportFailure(info.id, refusal.dataSpec.uri.toString())
                }
            }
            player.stop()
            scope.launch {
                runCatching {
                    StreamRepository.load(current.plan.info.serviceId, current.plan.info.url, forceRefresh = true)
                }.onSuccess { fresh ->
                    if (_nowPlaying.value !== current || exoPlayer !== player) return@onSuccess
                    play(
                        context,
                        current.request,
                        fresh,
                        position,
                        playWhenReady = playWhenReady,
                        requestedQuality = current.plan.selectedQuality.takeIf {
                            current.plan.qualityChosenByUser &&
                                info.serviceId != ServiceList.YouTube.serviceId
                        },
                        refreshingExpiredLinks = true
                    )
                }.onFailure {
                    if (_nowPlaying.value === current && exoPlayer === player) {
                        _failure.value = PlaybackFailure(current.request, it)
                    }
                }
            }
            return
        }
        _failure.value = PlaybackFailure(current.request, error)
    }

    /** Plays [requests] in order once the video page opens the first one. */
    fun setQueue(requests: List<VideoRequest>) {
        queue = requests
    }

    /**
     * Adds [request] after the last queued video. Returns false when nothing is playing, so the
     * caller should open the video instead.
     */
    fun enqueue(request: VideoRequest): Boolean {
        val current = _nowPlaying.value?.request ?: return false
        if (queue.none { it.url == current.url }) queue = listOf(current)
        if (queue.none { it.url == request.url }) queue = queue + request
        return true
    }

    private fun maybePlayNext() {
        val current = _nowPlaying.value ?: return
        val context = appContext ?: return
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
        val snapshot = queue
        scope.launch {
            for (next in snapshot.drop(index)) {
                val info = runCatching { StreamRepository.load(next.serviceId, next.url) }
                    .onFailure { Log.w(TAG, "Skipping queued video ${next.url}", it) }
                    .getOrNull() ?: continue
                // The user may have started something else while this one loaded.
                if (queue !== snapshot) return@launch
                play(context, next, info, startPositionMs = -1, playWhenReady = true)
                return@launch
            }
        }
    }

    private fun applyCaptions(player: Player? = exoPlayer) {
        player ?: return
        val builder = player.trackSelectionParameters.buildUpon()
        if (!_captionsEnabled.value) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).clearOverridesOfType(C.TRACK_TYPE_TEXT)
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            // Only the preferred subtitle track is attached, so selecting the text group is enough.
            val textGroup = player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_TEXT && it.isSupported }
            if (textGroup != null && !textGroup.isSelected) {
                builder.setOverrideForType(TrackSelectionOverride(textGroup.mediaTrackGroup, 0))
            }
        }
        player.trackSelectionParameters = builder.build()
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
        scope.launch {
            runCatching { VideoPage.host.history.markViewed(info) }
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
            showHigherResolutions = preferences.showHigherResolutions
        )
    }

    private fun metadataOf(info: StreamInfo, request: VideoRequest): MediaMetadata = MediaMetadata.Builder()
        .setTitle(info.name.ifEmpty { request.title })
        .setArtist(info.uploaderName.ifEmpty { request.uploaderName })
        .setArtworkUri((Images.best(info.thumbnails) ?: request.thumbnailUrl)?.let(Uri::parse))
        .build()
}
