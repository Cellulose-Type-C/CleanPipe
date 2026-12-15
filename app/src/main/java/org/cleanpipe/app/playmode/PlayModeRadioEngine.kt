package org.cleanpipe.app.playmode

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.app.core.playback.Media3Playback
import org.cleanpipe.app.util.ExtractorHelper
import org.cleanpipe.app.util.image.ImageStrategy
import org.cleanpipe.extractor.ServiceList
import org.cleanpipe.extractor.stream.StreamInfoItem
import org.cleanpipe.extractor.stream.StreamType
import org.cleanpipe.videopage.VideoPagePlayback
import org.cleanpipe.videopage.VideoRequest

/**
 * Spotify-inspired dedicated Radio Page & endless station engine for Play Mode.
 *
 * Builds a browsable Song Radio or Artist Radio station (seed + curated YouTube Mix / related
 * tracks) that powers the dedicated mobile Radio Page, lets the user preview, shuffle, save as a
 * playlist, pivot to any track's radio, or jump straight into playback without stutter, and keeps
 * refilling the station automatically while playing.
 */
object PlayModeRadioEngine {
    enum class Mode { SONG, ARTIST }

    data class State(
        val active: Boolean = false,
        val loading: Boolean = false,
        val loadingMore: Boolean = false,
        val mode: Mode = Mode.SONG,
        val seedTitle: String = "",
        val seedUploader: String = "",
        val seedUrl: String? = null,
        val seedServiceId: Int = ServiceList.YouTube.serviceId,
        val coverUrl: String? = null,
        val stationName: String = "",
        val tracks: List<VideoRequest> = emptyList(),
        val savedPlaylist: Boolean = false
    )

    private const val TAG = "PlayModeRadioEngine"
    private const val INITIAL_BATCH_TARGET = 24
    private const val REFILL_BATCH_TARGET = 14
    private const val REFILL_THRESHOLD = 3
    private const val MAX_HISTORY = 180

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val seenUrls = LinkedHashSet<String>()
    private var startJob: Job? = null
    private var refillJob: Job? = null
    private var observerJob: Job? = null

    /** Starts observing queue progression so active Radio stations stay endlessly topped up. */
    fun ensureObserving() {
        if (observerJob != null) return
        observerJob = scope.launch {
            VideoPagePlayback.snapshot.collect { snapshot ->
                val current = _state.value
                if (!current.active) return@collect

                if (!snapshot.audioMode || snapshot.items.isEmpty()) {
                    deactivatePlayback()
                    return@collect
                }
                // If the user explicitly opened a different playlist/queue, detach Radio playback
                // while keeping the browsable Radio Page tracks intact.
                val title = snapshot.queueTitle
                if (current.stationName.isNotBlank() &&
                    !title.isNullOrBlank() &&
                    title != current.stationName
                ) {
                    deactivatePlayback()
                    return@collect
                }

                snapshot.items.getOrNull(snapshot.index)?.url?.let(::rememberSeen)

                val remainingAhead = (snapshot.items.size - 1 - snapshot.index).coerceAtLeast(0)
                if (remainingAhead <= REFILL_THRESHOLD && !current.loading && refillJob?.isActive != true) {
                    val anchor = snapshot.items.lastOrNull() ?: snapshot.items.getOrNull(snapshot.index)
                    if (anchor != null) {
                        scheduleRefill(
                            serviceId = anchor.serviceId,
                            anchorUrl = anchor.url,
                            anchorUploader = anchor.uploader,
                            existingUrls = snapshot.items.mapTo(HashSet()) { it.url },
                            mode = current.mode,
                            appendToPlayback = true
                        )
                    }
                }
            }
        }
    }

    /**
     * Opens/builds a Song or Artist Radio station seeded from the currently playing track.
     * When [applyToPlayback] is true, seamlessly replaces upcoming tracks in Play Mode without
     * interrupting the current song; when false, loads the station cleanly for the dedicated
     * Radio Page so the user can browse, play, shuffle, or save it.
     */
    fun openStationFromCurrent(
        mode: Mode = Mode.SONG,
        applyToPlayback: Boolean = false,
        forceRefresh: Boolean = false,
        onResult: (started: Boolean, stationName: String) -> Unit = { _, _ -> }
    ) {
        ensureObserving()
        val snapshot = VideoPagePlayback.snapshot.value
        val current = snapshot.items.getOrNull(snapshot.index) ?: run {
            onResult(false, "")
            return
        }
        val seed = VideoRequest(
            serviceId = current.serviceId,
            url = current.url,
            title = current.title,
            uploaderName = current.uploader,
            uploaderUrl = current.uploaderUrl,
            uploaderAvatarUrl = current.uploaderAvatarUrl,
            thumbnailUrl = current.thumbnailUrl,
            durationSeconds = current.durationSeconds
        )

        val existing = _state.value
        if (!forceRefresh &&
            existing.seedUrl == seed.url &&
            existing.mode == mode &&
            existing.tracks.size > 1 &&
            !existing.loading
        ) {
            if (applyToPlayback && !existing.active) {
                val upcoming = existing.tracks.filterNot { it.url == seed.url }
                if (Media3Playback.replaceUpcoming(upcoming, existing.stationName)) {
                    _state.value = existing.copy(active = true)
                    onResult(true, existing.stationName)
                    return
                }
            }
            onResult(true, existing.stationName)
            return
        }

        buildStation(
            seed = seed,
            mode = mode,
            applyUpcomingToCurrent = applyToPlayback,
            onResult = onResult
        )
    }

    /**
     * Opens/builds a Song or Artist Radio station seeded from any chosen track (for example from
     * the Radio Page tracklist or More Like This).
     */
    fun openStationFromTrack(
        seed: VideoRequest,
        mode: Mode = Mode.SONG,
        onResult: (started: Boolean, stationName: String) -> Unit = { _, _ -> }
    ) {
        ensureObserving()
        buildStation(
            seed = seed,
            mode = mode,
            applyUpcomingToCurrent = false,
            onResult = onResult
        )
    }

    /** Convenience entry point used by quick "Start Radio" triggers (builds & activates playback). */
    fun startFromCurrent(
        mode: Mode = Mode.SONG,
        onResult: (started: Boolean, stationName: String) -> Unit = { _, _ -> }
    ) {
        openStationFromCurrent(
            mode = mode,
            applyToPlayback = true,
            forceRefresh = true,
            onResult = onResult
        )
    }

    /** Starts playing [seed] immediately in Play Mode and populates a fresh Radio station behind it. */
    fun startFromTrack(
        context: Context,
        seed: VideoRequest,
        mode: Mode = Mode.SONG,
        onResult: (started: Boolean, stationName: String) -> Unit = { _, _ -> }
    ) {
        ensureObserving()
        val seedLabel = labelFor(seed, mode)
        val stationName = buildStationName(seedLabel)
        Media3Playback.playQueue(
            context = context,
            requests = listOf(seed),
            startIndex = 0,
            startPositionMs = 0L,
            playWhenReady = true,
            queueTitle = stationName
        )
        buildStation(
            seed = seed,
            mode = mode,
            applyUpcomingToCurrent = true,
            onResult = onResult
        )
    }

    /**
     * Plays the currently loaded Radio Page station from [startIndex].
     * If [shuffle] is true, starts from a random track with shuffled order.
     */
    fun playStation(
        context: Context,
        startIndex: Int = 0,
        shuffle: Boolean = false
    ): Boolean {
        ensureObserving()
        val current = _state.value
        val tracks = current.tracks
        if (tracks.isEmpty()) return false

        val ordered = if (shuffle && tracks.size > 1) tracks.shuffled() else tracks
        val safeIndex = if (shuffle) 0 else startIndex.coerceIn(0, ordered.lastIndex)
        val snapshot = VideoPagePlayback.snapshot.value
        val activeUrl = snapshot.items.getOrNull(snapshot.index)?.url
        val target = ordered[safeIndex]

        // If the requested track is already playing and we're simply activating this station,
        // avoid restarting the stream — just replace upcoming tracks seamlessly.
        if (!shuffle &&
            snapshot.audioMode &&
            activeUrl == target.url &&
            safeIndex == 0
        ) {
            val upcoming = ordered.drop(1)
            if (Media3Playback.replaceUpcoming(upcoming, current.stationName)) {
                _state.value = current.copy(active = true, tracks = ordered)
                val player = VideoPagePlayback.existingPlayer()
                if (player != null && !player.isPlaying) {
                    player.play()
                }
                return true
            }
        }

        Media3Playback.playQueue(
            context = context,
            requests = ordered,
            startIndex = safeIndex,
            startPositionMs = 0L,
            playWhenReady = true,
            queueTitle = current.stationName
        )
        _state.value = current.copy(active = true, tracks = ordered)
        return true
    }

    /** Regenerates a fresh mix for the current station seed & mode. */
    fun refreshStation(
        onResult: (started: Boolean, stationName: String) -> Unit = { _, _ -> }
    ) {
        val current = _state.value
        val seed = current.tracks.firstOrNull { it.url == current.seedUrl }
            ?: current.tracks.firstOrNull()
        if (seed == null) {
            openStationFromCurrent(
                mode = current.mode,
                applyToPlayback = current.active,
                forceRefresh = true,
                onResult = onResult
            )
            return
        }
        val snapshot = VideoPagePlayback.snapshot.value
        val playingSameSeed = current.active &&
            snapshot.items.getOrNull(snapshot.index)?.url == seed.url
        buildStation(
            seed = seed,
            mode = current.mode,
            applyUpcomingToCurrent = playingSameSeed,
            onResult = onResult
        )
    }

    /** Manually loads another batch of tracks into the Radio Page (and active queue if playing). */
    fun loadMoreTracks() {
        val current = _state.value
        if (current.loading || current.loadingMore || refillJob?.isActive == true) return
        val anchor = current.tracks.lastOrNull() ?: return
        scheduleRefill(
            serviceId = anchor.serviceId,
            anchorUrl = anchor.url,
            anchorUploader = anchor.uploaderName.orEmpty(),
            existingUrls = current.tracks.mapTo(HashSet()) { it.url },
            mode = current.mode,
            appendToPlayback = current.active
        )
    }

    fun markSavedPlaylist() {
        _state.value = _state.value.copy(savedPlaylist = true)
    }

    /** Stops endless Radio auto-refill while keeping the current track playing. */
    fun stop() {
        startJob?.cancel()
        refillJob?.cancel()
        startJob = null
        refillJob = null
        _state.value = _state.value.copy(active = false, loading = false, loadingMore = false)
    }

    private fun deactivatePlayback() {
        refillJob?.cancel()
        refillJob = null
        _state.value = _state.value.copy(active = false, loadingMore = false)
    }

    private fun buildStation(
        seed: VideoRequest,
        mode: Mode,
        applyUpcomingToCurrent: Boolean,
        onResult: (started: Boolean, stationName: String) -> Unit
    ) {
        val seedLabel = labelFor(seed, mode)
        val stationName = buildStationName(seedLabel)

        startJob?.cancel()
        refillJob?.cancel()
        synchronized(seenUrls) {
            seenUrls.clear()
            seenUrls.add(seed.url)
        }
        _state.value = State(
            active = applyUpcomingToCurrent,
            loading = true,
            loadingMore = false,
            mode = mode,
            seedTitle = seed.title.orEmpty(),
            seedUploader = seed.uploaderName.orEmpty(),
            seedUrl = seed.url,
            seedServiceId = seed.serviceId,
            coverUrl = seed.thumbnailUrl,
            stationName = stationName,
            tracks = listOf(seed),
            savedPlaylist = false
        )

        startJob = scope.launch {
            val fetched = try {
                fetchRadioTracks(
                    serviceId = seed.serviceId,
                    seedUrl = seed.url,
                    seedUploader = seed.uploaderName.orEmpty(),
                    mode = mode,
                    excludeUrls = setOf(seed.url),
                    targetCount = INITIAL_BATCH_TARGET
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "Could not build Play Mode Radio station", error)
                emptyList()
            }

            if (fetched.isEmpty()) {
                _state.value = _state.value.copy(active = false, loading = false)
                onResult(false, stationName)
                return@launch
            }

            fetched.forEach { rememberSeen(it.url) }
            val fullList = listOf(seed) + fetched

            var isActive = false
            if (applyUpcomingToCurrent) {
                val applied = Media3Playback.replaceUpcoming(fetched, stationName)
                isActive = applied
                if (!applied) {
                    _state.value = _state.value.copy(
                        active = false,
                        loading = false,
                        tracks = fullList
                    )
                    onResult(false, stationName)
                    return@launch
                }
            }

            _state.value = _state.value.copy(
                active = isActive,
                loading = false,
                tracks = fullList
            )
            onResult(true, stationName)
        }
    }

    private fun scheduleRefill(
        serviceId: Int,
        anchorUrl: String,
        anchorUploader: String,
        existingUrls: Set<String>,
        mode: Mode,
        appendToPlayback: Boolean
    ) {
        refillJob?.cancel()
        _state.value = _state.value.copy(loadingMore = true)
        refillJob = scope.launch {
            val excluded = HashSet<String>(existingUrls).apply {
                synchronized(seenUrls) { addAll(seenUrls) }
            }
            val tracks = try {
                fetchRadioTracks(
                    serviceId = serviceId,
                    seedUrl = anchorUrl,
                    seedUploader = anchorUploader,
                    mode = mode,
                    excludeUrls = excluded,
                    targetCount = REFILL_BATCH_TARGET
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "Radio refill failed", error)
                emptyList()
            }
            val current = _state.value
            if (tracks.isEmpty()) {
                _state.value = current.copy(loadingMore = false)
                return@launch
            }
            tracks.forEach { rememberSeen(it.url) }
            val existingSet = current.tracks.mapTo(HashSet()) { it.url }
            val uniqueNew = tracks.filter { existingSet.add(it.url) }
            _state.value = current.copy(
                loadingMore = false,
                tracks = current.tracks + uniqueNew,
                savedPlaylist = false
            )
            if (appendToPlayback && current.active && uniqueNew.isNotEmpty()) {
                Media3Playback.enqueue(uniqueNew, next = false)
            }
        }
    }

    private suspend fun fetchRadioTracks(
        serviceId: Int,
        seedUrl: String,
        seedUploader: String,
        mode: Mode,
        excludeUrls: Set<String>,
        targetCount: Int
    ): List<VideoRequest> = withContext(Dispatchers.IO) {
        val collected = LinkedHashMap<String, VideoRequest>()
        val isYouTube = serviceId == ServiceList.YouTube.serviceId

        fun addCandidate(stream: StreamInfoItem) {
            if (collected.size >= targetCount) return
            if (stream.url.isBlank() || stream.url in excludeUrls || stream.url in collected) return
            if (stream.streamType == StreamType.LIVE_STREAM || stream.streamType == StreamType.AUDIO_LIVE_STREAM) return
            collected[stream.url] = stream.toRadioVideoRequest()
        }

        // 1. Primary source: YouTube auto-generated Mix playlist (RD<videoId>)
        val videoId = if (isYouTube) extractYouTubeVideoId(seedUrl) else null
        if (videoId != null) {
            val mixUrl = "https://www.youtube.com/watch?v=$videoId&list=RD$videoId"
            val mixInfo = runCatching {
                ExtractorHelper.getPlaylistInfo(serviceId, mixUrl, false)
            }.onFailure { error ->
                if (error is CancellationException) throw error
                Log.d(TAG, "YouTube Mix unavailable for $videoId, falling back to related items")
            }.getOrNull()

            mixInfo?.relatedItems
                ?.filterIsInstance<StreamInfoItem>()
                ?.let { items ->
                    val ordered = orderForMode(items, seedUploader, mode)
                    ordered.forEach(::addCandidate)
                }
        }

        // 2. Fallback / supplement: StreamInfo related items
        if (collected.size < targetCount) {
            val streamInfo = runCatching {
                ExtractorHelper.getStreamInfo(serviceId, seedUrl, false)
            }.onFailure { error ->
                if (error is CancellationException) throw error
            }.getOrNull()

            streamInfo?.relatedItems
                ?.filterIsInstance<StreamInfoItem>()
                ?.let { items ->
                    val ordered = orderForMode(items, seedUploader, mode)
                    ordered.forEach(::addCandidate)
                }
        }

        // 3. Second-hop expansion if the first pass returned fewer than 6 tracks
        if (collected.size < 6 && collected.isNotEmpty()) {
            val hopSeed = collected.values.first()
            val hopInfo = runCatching {
                ExtractorHelper.getStreamInfo(hopSeed.serviceId, hopSeed.url, false)
            }.onFailure { error ->
                if (error is CancellationException) throw error
            }.getOrNull()

            hopInfo?.relatedItems
                ?.filterIsInstance<StreamInfoItem>()
                ?.forEach(::addCandidate)
        }

        collected.values.toList()
    }

    private fun orderForMode(
        items: List<StreamInfoItem>,
        seedUploader: String,
        mode: Mode
    ): List<StreamInfoItem> {
        if (seedUploader.isBlank()) return items
        val sameArtist = items.filter { it.uploaderName.equals(seedUploader, ignoreCase = true) }
        val otherArtists = items.filterNot { it.uploaderName.equals(seedUploader, ignoreCase = true) }
        if (sameArtist.isEmpty() || otherArtists.isEmpty()) return items

        val result = ArrayList<StreamInfoItem>(items.size)
        var iSame = 0
        var iOther = 0
        when (mode) {
            Mode.ARTIST -> {
                while (iSame < sameArtist.size || iOther < otherArtists.size) {
                    if (iSame < sameArtist.size) result.add(sameArtist[iSame++])
                    if (iOther < otherArtists.size) result.add(otherArtists[iOther++])
                }
            }

            Mode.SONG -> {
                while (iSame < sameArtist.size || iOther < otherArtists.size) {
                    if (iOther < otherArtists.size) result.add(otherArtists[iOther++])
                    if (iOther < otherArtists.size) result.add(otherArtists[iOther++])
                    if (iSame < sameArtist.size) result.add(sameArtist[iSame++])
                }
            }
        }
        return result
    }

    private fun StreamInfoItem.toRadioVideoRequest(): VideoRequest = VideoRequest(
        serviceId = serviceId,
        url = url,
        title = name,
        uploaderName = uploaderName,
        uploaderUrl = uploaderUrl,
        uploaderAvatarUrl = ImageStrategy.choosePreferredImage(uploaderAvatars),
        thumbnailUrl = ImageStrategy.choosePreferredImage(thumbnails),
        durationSeconds = duration
    )

    private fun rememberSeen(url: String) {
        synchronized(seenUrls) {
            seenUrls.add(url)
            while (seenUrls.size > MAX_HISTORY) {
                val oldest = seenUrls.firstOrNull() ?: break
                seenUrls.remove(oldest)
            }
        }
    }

    private fun labelFor(seed: VideoRequest, mode: Mode): String = when (mode) {
        Mode.ARTIST -> seed.uploaderName?.takeIf { it.isNotBlank() } ?: seed.title.orEmpty()
        Mode.SONG -> seed.title?.takeIf { it.isNotBlank() } ?: seed.uploaderName.orEmpty()
    }

    private fun buildStationName(seedLabel: String): String {
        val clean = seedLabel.trim()
        return when {
            clean.isEmpty() -> "Play Mode Radio"
            clean.endsWith("Radio", ignoreCase = true) -> clean
            else -> "$clean Radio"
        }
    }

    private fun extractYouTubeVideoId(url: String): String? {
        runCatching {
            val id = ServiceList.YouTube.streamLHFactory.getId(url)
            if (!id.isNullOrBlank()) return id
        }
        return runCatching {
            val uri = Uri.parse(url)
            uri.getQueryParameter("v")?.takeIf { it.isNotBlank() }
                ?: when {
                    uri.host?.contains("youtu.be", ignoreCase = true) == true ->
                        uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }

                    uri.pathSegments.size >= 2 &&
                        (uri.pathSegments[0] == "shorts" || uri.pathSegments[0] == "live" || uri.pathSegments[0] == "embed") ->
                        uri.pathSegments[1].takeIf { it.isNotBlank() }

                    else -> null
                }
        }.getOrNull()
    }
}
