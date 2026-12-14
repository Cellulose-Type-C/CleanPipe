package org.cleanpipe.videopage.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.cleanpipe.ui.platform.PlatformLog
import org.cleanpipe.videopage.ChannelSubscription
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.VideoReaction
import org.cleanpipe.videopage.VideoRequest
import org.cleanpipe.videopage.data.Comment
import org.cleanpipe.videopage.data.CommentNode
import org.cleanpipe.videopage.data.CommentThreading
import org.cleanpipe.videopage.data.CommentsRepository
import org.cleanpipe.videopage.data.ReturnYouTubeDislikeRepository
import org.cleanpipe.videopage.data.SponsorBlockRepository
import org.cleanpipe.videopage.data.SponsorSegment
import org.cleanpipe.videopage.data.SponsorSkipMode
import org.cleanpipe.videopage.data.StreamRepository
import org.cleanpipe.videopage.data.channelUrl
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.cleanpipe.extractor.NewPipe
import org.cleanpipe.extractor.Page
import org.cleanpipe.extractor.ServiceList
import org.cleanpipe.extractor.StreamingService
import org.cleanpipe.extractor.stream.StreamExtractor
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.StreamInfoItem

internal sealed interface DetailsState {
    data object Loading : DetailsState
    data class Loaded(val info: StreamInfo) : DetailsState
    data class Failed(val error: Throwable) : DetailsState

    /** The video has an age limit and the app is set to hide age-restricted content. */
    data object AgeRestricted : DetailsState
}

internal data class SubscriptionUi(
    val subscribed: Boolean = false,
    val notificationsEnabled: Boolean = false,
    /** False until the first answer from the database arrives. */
    val known: Boolean = false,
    val busy: Boolean = false
)

internal data class RepliesUi(
    val items: List<Comment> = emptyList(),
    val nextPage: Page? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val threads: List<CommentNode> = emptyList()
)

internal data class CommentsUi(
    val status: Status = Status.LOADING,
    val comments: List<Comment> = emptyList(),
    val nextPage: Page? = null,
    val loadingMore: Boolean = false,
    /** The last load-more attempt failed; the footer offers a retry instead of the spinner. */
    val moreFailed: Boolean = false,
    val totalCount: Int = -1,
    val replies: Map<String, RepliesUi> = emptyMap(),
    /** Replies (depth ≥ 1) folded to one header line, together with everything under them. */
    val collapsed: Set<String> = emptySet(),
    /** Top-level comments whose loaded replies are hidden completely. The comment stays visible. */
    val hiddenThreads: Set<String> = emptySet()
) {
    enum class Status { HIDDEN, LOADING, LOADED, DISABLED, FAILED }
}

/**
 * Ids of the direct replies of [parentId], whether it is a top-level comment or a reply.
 * Pure so the fold behaviour can be unit-tested without the ViewModel.
 */
internal fun directChildIds(state: CommentsUi, parentId: String): List<String> {
    val fromRepliesMap = state.replies[parentId]?.threads.orEmpty().map { it.comment.id }

    fun find(nodes: List<CommentNode>): CommentNode? {
        for (node in nodes) {
            if (node.comment.id == parentId) return node
            find(node.children)?.let { return it }
        }
        return null
    }

    val fromTree = state.replies.values.firstNotNullOfOrNull { find(it.threads) }
        ?.children.orEmpty().map { it.comment.id }
    return (fromTree + fromRepliesMap).distinct()
}

/** Folds or unfolds one reply. Top-level comments are never folded. */
internal fun toggledCollapsed(state: CommentsUi, commentId: String): Set<String> {
    if (state.comments.any { it.id == commentId }) return state.collapsed
    return if (commentId in state.collapsed) state.collapsed - commentId else state.collapsed + commentId
}

/**
 * Folds every direct reply of [parentId], or unfolds them all when none is open.
 * [parentId] can be a top-level comment or a reply.
 */
internal fun toggledChildren(state: CommentsUi, parentId: String): Set<String> {
    val children = directChildIds(state, parentId)
    if (children.isEmpty()) return state.collapsed
    val anyOpen = children.any { it !in state.collapsed }
    return if (anyOpen) state.collapsed + children else state.collapsed - children.toSet()
}

internal class VideoPageViewModel : ViewModel() {
    private val host get() = VideoPage.host

    private val _request = MutableStateFlow<VideoRequest?>(null)
    val request: StateFlow<VideoRequest?> = _request.asStateFlow()

    private val _details = MutableStateFlow<DetailsState>(DetailsState.Loading)
    val details: StateFlow<DetailsState> = _details.asStateFlow()

    private val _filteredRelated = MutableStateFlow<List<StreamInfoItem>?>(null)
    val filteredRelated: StateFlow<List<StreamInfoItem>?> = _filteredRelated.asStateFlow()

    private val _subscription = MutableStateFlow(SubscriptionUi())
    val subscription: StateFlow<SubscriptionUi> = _subscription.asStateFlow()

    private val _reaction = MutableStateFlow(VideoReaction.NONE)
    val reaction: StateFlow<VideoReaction> = _reaction.asStateFlow()

    private val _comments = MutableStateFlow(CommentsUi())
    val comments: StateFlow<CommentsUi> = _comments.asStateFlow()

    private val _autoplayNext = MutableStateFlow(host.preferences.autoplayNext)
    val autoplayNext: StateFlow<Boolean> = _autoplayNext.asStateFlow()

    private val _playbackHeld = MutableStateFlow(false)

    /**
     * Whether this video is shown but not started, because Play mode or the popup has the sound.
     * The page then shows the picture with a play button, and playing it takes the sound over.
     */
    val playbackHeld: StateFlow<Boolean> = _playbackHeld.asStateFlow()

    private val _dislikeCount = MutableStateFlow<Long?>(null)
    val dislikeCount: StateFlow<Long?> = _dislikeCount.asStateFlow()

    private val _sponsorSegments = MutableStateFlow<List<SponsorSegment>>(emptyList())
    val sponsorSegments: StateFlow<List<SponsorSegment>> = _sponsorSegments.asStateFlow()

    /**
     * Whether Play mode is playing its own queue, so the page offers to add the video to it. The
     * app answers with a cheap lookup, so the page re-asks while it is shown and the pill follows
     * Play mode starting and stopping.
     */
    val playModeActive: StateFlow<Boolean> = flow {
        while (true) {
            emit(host.isPlayModeActive())
            delay(1000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), host.isPlayModeActive())

    val player = PlaybackEngine.player
    val nowPlaying = PlaybackEngine.nowPlaying
    val playbackFailure = PlaybackEngine.failure
    val captionsEnabled = PlaybackEngine.captionsEnabled

    private var detailsJob: Job? = null
    private var dislikeJob: Job? = null
    private var sponsorJob: Job? = null
    private var relatedJob: Job? = null
    private var filteredRelatedForUrl: String? = null
    private var commentsJob: Job? = null
    /** The URL whose comments were already asked for, so they are asked for once per video. */
    private var commentsStartedForUrl: String? = null
    private var subscriptionJob: Job? = null
    private var reactionJob: Job? = null

    init {
        viewModelScope.launch {
            _details.collect(::updateFilteredRelated)
        }
        // When the engine moves on by itself (autoplay), the page follows it.
        viewModelScope.launch {
            var previousUrl: String? = null
            PlaybackEngine.nowPlaying.collect { now ->
                val shown = _request.value
                if (now != null && shown != null && previousUrl == shown.url && now.request.url != shown.url) {
                    open(now.request, startPlayback = false)
                }
                if (now != null && shown?.url == now.request.url &&
                    (_details.value as? DetailsState.Loaded)?.info !== now.plan.info
                ) {
                    // A fallback refresh changes the available qualities for the same video.
                    _details.value = DetailsState.Loaded(now.plan.info)
                }
                previousUrl = now?.request?.url
            }
        }
    }

    /**
     * Shows [request]. The page prepares playback once the stream info is in, unless this video
     * is already playing or a background queue is active. Browsing leaves that queue alone.
     */
    fun open(request: VideoRequest, startPlayback: Boolean = true) {
        if (_request.value?.url == request.url &&
            _details.value !is DetailsState.Failed &&
            _details.value !is DetailsState.AgeRestricted
        ) {
            if (request.startPositionMs > 0L) {
                playIfIdle(request.startPositionMs)
            }
            return
        }
        val urlChanged = _request.value?.url != request.url
        _request.value = request
        _details.value = StreamRepository.cached(request.serviceId, request.url)
            ?.let { detailsStateFor(it) }
            ?: DetailsState.Loading

        val alreadyPlaying = PlaybackEngine.nowPlaying.value?.request?.url == request.url
        val held = startPlayback && !alreadyPlaying && host.isBackgroundPlaybackActive()
        _playbackHeld.value = held
        val preparePlayback = startPlayback && !alreadyPlaying && !held
        if (preparePlayback) {
            // Don't let the previous video keep talking while the new one loads.
            PlaybackEngine.existingSession()?.stop()
        }

        observeSubscription(request.serviceId, request.uploaderUrl)
        observeReaction(request.serviceId, request.url)
        loadDetails(request, preparePlayback)
        // The comments are fetched when the page shows them (see ensureCommentsLoaded), which
        // keeps videos whose comments are never looked at from costing their heavy request.
        // Only a change of video resets them: the same video reopened after a failure keeps
        // its retry-able comment state, as the page does not recompose for the same url.
        if (urlChanged) {
            _dislikeCount.value = null
            dislikeJob?.cancel()
            dislikeJob = null
            _sponsorSegments.value = emptyList()
            sponsorJob?.cancel()
            sponsorJob = null
            commentsJob?.cancel()
            commentsJob = null
            _comments.value = CommentsUi()
            commentsStartedForUrl = null
        }
    }

    /** Forgets the current video (the mini player was closed). */
    fun close() {
        detailsJob?.cancel()
        detailsJob = null
        dislikeJob?.cancel()
        dislikeJob = null
        sponsorJob?.cancel()
        sponsorJob = null
        relatedJob?.cancel()
        relatedJob = null
        commentsJob?.cancel()
        commentsJob = null
        subscriptionJob?.cancel()
        subscriptionJob = null
        reactionJob?.cancel()
        reactionJob = null
        _request.value = null
        _playbackHeld.value = false
        _details.value = DetailsState.Loading
        _filteredRelated.value = null
        filteredRelatedForUrl = null
        _dislikeCount.value = null
        _sponsorSegments.value = emptyList()
        _comments.value = CommentsUi()
        commentsStartedForUrl = null
        _subscription.value = SubscriptionUi()
        _reaction.value = VideoReaction.NONE
    }

    private fun updateFilteredRelated(state: DetailsState) {
        relatedJob?.cancel()
        val info = (state as? DetailsState.Loaded)?.info
        if (info == null) {
            _filteredRelated.value = null
            filteredRelatedForUrl = null
            return
        }
        val raw = info.relatedItems.orEmpty().filterIsInstance<StreamInfoItem>().distinctBy { it.url }
        if (raw.isEmpty()) {
            _filteredRelated.value = emptyList()
            filteredRelatedForUrl = info.url
            return
        }
        // Keep existing Up Next items visible if the same video merely refreshed its stream info.
        if (filteredRelatedForUrl != info.url) {
            _filteredRelated.value = null
        }
        relatedJob = viewModelScope.launch {
            val filtered = try {
                host.filterRelatedForCountry(raw)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                raw
            }
            if ((_details.value as? DetailsState.Loaded)?.info === info) {
                _filteredRelated.value = filtered
                filteredRelatedForUrl = info.url
            }
        }
    }

    fun openRelated(item: StreamInfoItem) {
        VideoPage.prefetch(item.serviceId, item.url)
        open(VideoRequest.of(item))
    }

    fun retry() {
        val request = _request.value ?: return
        _details.value = DetailsState.Loading
        _playbackHeld.value = false
        loadDetails(request, startPlayback = true, forceRefresh = true)
        if (_comments.value.status == CommentsUi.Status.FAILED) loadComments(request)
    }

    fun retryComments() {
        val request = _request.value ?: return
        if (_comments.value.status == CommentsUi.Status.FAILED) {
            loadComments(request)
        }
    }

    fun retryPlayback() {
        val request = _request.value ?: return
        val position = PlaybackEngine.existingSession()?.currentPosition ?: request.startPositionMs
        _playbackHeld.value = false
        PlaybackEngine.setAudioOnly(false)
        _details.value = DetailsState.Loading
        loadDetails(
            request = request.copy(startPositionMs = if (position > 0) position else request.startPositionMs),
            startPlayback = true,
            forceRefresh = true
        )
    }

    fun playIfIdle(startPositionMs: Long? = null) {
        val request = _request.value ?: return
        val info = (_details.value as? DetailsState.Loaded)?.info ?: return
        if (PlaybackEngine.nowPlaying.value?.request?.url != request.url) {
            _playbackHeld.value = false
            PlaybackEngine.setAudioOnly(false)
            PlaybackEngine.play(
                VideoPage.host.context,
                request,
                info,
                startPositionMs ?: request.startPositionMs,
                playWhenReady = true
            )
        } else if (startPositionMs != null) {
            PlaybackEngine.existingSession()?.seekTo(startPositionMs)
        }
    }

    /**
     * Wraps freshly loaded details, refusing videos with an age limit while age-restricted content
     * is switched off in the app's settings.
     */
    private fun detailsStateFor(info: StreamInfo): DetailsState =
        if (info.ageLimit != StreamExtractor.NO_AGE_LIMIT && !host.preferences.showAgeRestrictedContent) {
            DetailsState.AgeRestricted
        } else {
            DetailsState.Loaded(info)
        }

    private fun loadDetails(request: VideoRequest, startPlayback: Boolean, forceRefresh: Boolean = false) {
        detailsJob?.cancel()
        detailsJob = viewModelScope.launch {
            runCatching { StreamRepository.load(request.serviceId, request.url, forceRefresh) }
                .onSuccess { info ->
                    if (_request.value?.url != request.url) return@onSuccess
                    val state = detailsStateFor(info)
                    _details.value = state
                    if (request.uploaderUrl != info.channelUrl) {
                        observeSubscription(info.serviceId, info.channelUrl)
                    }
                    if (state !is DetailsState.Loaded) {
                        return@onSuccess
                    }
                    if (info.dislikeCount >= 0L) {
                        _dislikeCount.value = info.dislikeCount
                    } else if (info.serviceId == ServiceList.YouTube.serviceId) {
                        dislikeJob?.cancel()
                        dislikeJob = viewModelScope.launch {
                            val count = ReturnYouTubeDislikeRepository.fetchDislikes(info.id)
                            if (_request.value?.url == request.url && count != null) {
                                _dislikeCount.value = count
                            }
                        }
                    }
                    val prefs = host.preferences
                    val isLive = info.streamType == org.cleanpipe.extractor.stream.StreamType.LIVE_STREAM ||
                        info.streamType == org.cleanpipe.extractor.stream.StreamType.AUDIO_LIVE_STREAM
                    if (info.serviceId == ServiceList.YouTube.serviceId &&
                        !isLive &&
                        prefs.sponsorBlockEnabled &&
                        prefs.sponsorBlockMode != SponsorSkipMode.OFF
                    ) {
                        val categories = prefs.sponsorBlockCategories
                        sponsorJob?.cancel()
                        sponsorJob = viewModelScope.launch {
                            val segments = SponsorBlockRepository.fetchSegments(info.id, categories)
                            if (_request.value?.url == request.url) {
                                _sponsorSegments.value = segments
                            }
                        }
                    } else {
                        sponsorJob?.cancel()
                        sponsorJob = null
                        _sponsorSegments.value = emptyList()
                    }
                    // Play Mode may have started while the details were loading.
                    if (startPlayback && host.isBackgroundPlaybackActive()) {
                        _playbackHeld.value = true
                    } else if (startPlayback) {
                        PlaybackEngine.setAudioOnly(false)
                        PlaybackEngine.play(
                            VideoPage.host.context,
                            request,
                            info,
                            request.startPositionMs,
                            playWhenReady = host.preferences.autoplayOnOpen()
                        )
                    }
                }
                .onFailure { error ->
                    if (_request.value?.url == request.url) _details.value = DetailsState.Failed(error)
                }
        }
    }

    // region Subscription

    private fun observeSubscription(serviceId: Int, channelUrl: String?) {
        subscriptionJob?.cancel()
        _subscription.value = SubscriptionUi()
        if (channelUrl.isNullOrEmpty()) return
        subscriptionJob = viewModelScope.launch {
            host.subscriptions.observe(serviceId, channelUrl).collect { entry: ChannelSubscription? ->
                _subscription.update {
                    it.copy(
                        subscribed = entry != null,
                        notificationsEnabled = entry?.notificationsEnabled == true,
                        known = true,
                        busy = false
                    )
                }
            }
        }
    }

    fun toggleSubscription() {
        val info = (_details.value as? DetailsState.Loaded)?.info ?: return
        val current = _subscription.value
        if (!current.known || current.busy || info.channelUrl.isNullOrBlank()) return
        _subscription.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching {
                if (current.subscribed) {
                    host.subscriptions.unsubscribe(info.serviceId, info.channelUrl)
                } else {
                    host.subscriptions.subscribe(info)
                }
            }.onFailure { _subscription.update { it.copy(busy = false) } }
            delay(500)
            if (_subscription.value.busy) {
                _subscription.update { it.copy(busy = false) }
            }
        }
    }

    fun toggleNotifications() {
        val info = (_details.value as? DetailsState.Loaded)?.info ?: return
        val current = _subscription.value
        if (!current.subscribed || current.busy || info.channelUrl.isNullOrBlank()) return
        _subscription.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching {
                host.subscriptions.setNotificationsEnabled(
                    info.serviceId,
                    info.channelUrl,
                    !current.notificationsEnabled
                )
            }.onFailure { _subscription.update { it.copy(busy = false) } }
            delay(500)
            if (_subscription.value.busy) {
                _subscription.update { it.copy(busy = false) }
            }
        }
    }

    // endregion

    // region Reactions

    private fun observeReaction(serviceId: Int, url: String) {
        reactionJob?.cancel()
        _reaction.value = VideoReaction.NONE
        reactionJob = viewModelScope.launch {
            host.reactions.observe(serviceId, url).collect { _reaction.value = it }
        }
    }

    fun toggleLike() = toggleReaction(VideoReaction.LIKE)

    fun toggleDislike() = toggleReaction(VideoReaction.DISLIKE)

    private fun toggleReaction(reaction: VideoReaction) {
        val request = _request.value ?: return
        val previous = _reaction.value
        val next = if (previous == reaction) VideoReaction.NONE else reaction
        _reaction.value = next
        runCatching { host.reactions.set(request.serviceId, request.url, next) }
            .onFailure {
                PlatformLog.w(TAG, "Could not save the reaction for ${request.url}", it)
                _reaction.value = previous
            }
    }

    // endregion

    // region Comments

    /**
     * Starts loading the comments when they have not been started yet. The page calls it when it
     * shows the comments teaser, so the comments of a video which the user never looks at are
     * not fetched at all.
     */
    fun ensureCommentsLoaded() {
        val request = _request.value ?: return
        if (commentsStartedForUrl == request.url) return
        loadComments(request)
    }

    private fun loadComments(request: VideoRequest) {
        commentsJob?.cancel()
        commentsStartedForUrl = request.url
        if (!host.preferences.showComments || !supportsComments(request.serviceId)) {
            _comments.value = CommentsUi(status = CommentsUi.Status.HIDDEN)
            return
        }
        _comments.value = CommentsUi(status = CommentsUi.Status.LOADING)
        commentsJob = viewModelScope.launch {
            // The page can have moved on to another video while this was loading; only the
            // comments of the video it shows are written.
            fun stillCurrent() = _request.value?.url == request.url
            runCatching { CommentsRepository.firstPage(request.serviceId, request.url) }
                .onSuccess { page ->
                    if (!stillCurrent()) return@onSuccess
                    _comments.value = CommentsUi(
                        status = if (page.disabled) CommentsUi.Status.DISABLED else CommentsUi.Status.LOADED,
                        comments = page.comments.distinctBy(Comment::id),
                        nextPage = page.nextPage,
                        totalCount = page.totalCount
                    )
                }
                .onFailure { if (stillCurrent()) _comments.value = CommentsUi(status = CommentsUi.Status.FAILED) }
        }
    }

    private fun supportsComments(serviceId: Int): Boolean = runCatching {
        NewPipe.getService(serviceId).serviceInfo.mediaCapabilities
            .contains(StreamingService.ServiceInfo.MediaCapability.COMMENTS)
    }.getOrDefault(false)

    fun loadMoreComments() {
        val request = _request.value ?: return
        val state = _comments.value
        val page = state.nextPage ?: return
        if (state.loadingMore) return
        _comments.update { it.copy(loadingMore = true, moreFailed = false) }
        viewModelScope.launch {
            // The page can have moved on to another video while this was loading.
            fun stillCurrent() = _request.value?.url == request.url
            runCatching { CommentsRepository.more(request.serviceId, request.url, page) }
                .onSuccess { more ->
                    if (!stillCurrent()) return@onSuccess
                    _comments.update {
                        it.copy(
                            comments = (it.comments + more.comments).distinctBy(Comment::id),
                            nextPage = more.nextPage,
                            loadingMore = false
                        )
                    }
                }
                .onFailure {
                    // Keeping the page would re-trigger nothing by itself; the footer shows a
                    // retry while moreFailed is set, and this flag turns the spinner into it.
                    if (stillCurrent()) _comments.update { it.copy(loadingMore = false, moreFailed = true) }
                }
        }
    }

    /** Loads the first page of replies, or the next one when some are already shown. */
    fun loadReplies(comment: Comment) {
        val request = _request.value ?: return
        val existing = _comments.value.replies[comment.id]
        val page = existing?.nextPage ?: comment.repliesPage ?: return
        if (existing?.loading == true) return
        // Anything loaded from here on is shown, even when the thread was hidden before.
        _comments.update { it.copy(hiddenThreads = it.hiddenThreads - comment.id) }
        updateReplies(comment.id) { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            // The page can have moved on to another video while this was loading.
            fun stillCurrent() = _request.value?.url == request.url
            runCatching { CommentsRepository.more(request.serviceId, request.url, page) }
                .onSuccess { result ->
                    if (!stillCurrent()) return@onSuccess
                    updateReplies(comment.id) {
                        val items = (it.items + result.comments).distinctBy(Comment::id)
                        it.copy(
                            items = items,
                            nextPage = result.nextPage,
                            loading = false,
                            threads = CommentThreading.thread(items, rootAuthor = comment.author)
                        )
                    }
                }
                .onFailure {
                    if (stillCurrent()) updateReplies(comment.id) { it.copy(loading = false, failed = true) }
                }
        }
    }

    /** Folds or unfolds one reply. A thread-line tap never folds a top-level comment. */
    fun toggleCollapsed(commentId: String) {
        _comments.update {
            it.copy(collapsed = toggledCollapsed(it, commentId))
        }
    }

    /** Thread-line tap: folds or unfolds every direct reply of [parentId]. */
    fun toggleChildren(parentId: String) {
        _comments.update { state ->
            val collapsed = toggledChildren(state, parentId)
            if (collapsed == state.collapsed) state else state.copy(collapsed = collapsed)
        }
    }

    /** "View N replies" / "Show N replies" / "Hide replies" of a top-level comment. */
    fun toggleReplies(comment: Comment) {
        val state = _comments.value
        val replies = state.replies[comment.id]
        when {
            replies == null || (replies.items.isEmpty() && !replies.loading) -> loadReplies(comment)
            comment.id in state.hiddenThreads ->
                _comments.update { it.copy(hiddenThreads = it.hiddenThreads - comment.id) }
            else ->
                _comments.update { it.copy(hiddenThreads = it.hiddenThreads + comment.id) }
        }
    }

    private fun updateReplies(commentId: String, change: (RepliesUi) -> RepliesUi) {
        _comments.update { state ->
            state.copy(replies = state.replies + (commentId to change(state.replies[commentId] ?: RepliesUi())))
        }
    }

    // endregion

    fun setAutoplayNext(enabled: Boolean) {
        host.preferences.autoplayNext = enabled
        _autoplayNext.value = enabled
    }

    private companion object {
        const val TAG = "VideoPageViewModel"
    }
}
