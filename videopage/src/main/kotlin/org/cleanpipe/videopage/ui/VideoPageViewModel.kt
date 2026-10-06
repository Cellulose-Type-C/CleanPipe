package org.cleanpipe.videopage.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.cleanpipe.videopage.ChannelSubscription
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.VideoRequest
import org.cleanpipe.videopage.data.Comment
import org.cleanpipe.videopage.data.CommentNode
import org.cleanpipe.videopage.data.CommentThreading
import org.cleanpipe.videopage.data.CommentsRepository
import org.cleanpipe.videopage.data.StreamRepository
import org.cleanpipe.videopage.data.channelUrl
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

internal sealed interface DetailsState {
    data object Loading : DetailsState
    data class Loaded(val info: StreamInfo) : DetailsState
    data class Failed(val error: Throwable) : DetailsState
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
    val totalCount: Int = -1,
    val replies: Map<String, RepliesUi> = emptyMap(),
    val collapsed: Set<String> = emptySet()
) {
    enum class Status { HIDDEN, LOADING, LOADED, DISABLED, FAILED }
}

internal class VideoPageViewModel(application: Application) : AndroidViewModel(application) {
    private val host get() = VideoPage.host

    private val _request = MutableStateFlow<VideoRequest?>(null)
    val request: StateFlow<VideoRequest?> = _request.asStateFlow()

    private val _details = MutableStateFlow<DetailsState>(DetailsState.Loading)
    val details: StateFlow<DetailsState> = _details.asStateFlow()

    private val _subscription = MutableStateFlow(SubscriptionUi())
    val subscription: StateFlow<SubscriptionUi> = _subscription.asStateFlow()

    private val _comments = MutableStateFlow(CommentsUi())
    val comments: StateFlow<CommentsUi> = _comments.asStateFlow()

    private val _autoplayNext = MutableStateFlow(host.preferences.autoplayNext)
    val autoplayNext: StateFlow<Boolean> = _autoplayNext.asStateFlow()

    val player = PlaybackEngine.player
    val nowPlaying = PlaybackEngine.nowPlaying
    val playbackFailure = PlaybackEngine.failure
    val captionsEnabled = PlaybackEngine.captionsEnabled

    private var detailsJob: Job? = null
    private var commentsJob: Job? = null
    private var subscriptionJob: Job? = null

    init {
        // When the engine moves on by itself (autoplay), the page follows it.
        viewModelScope.launch {
            var previousUrl: String? = null
            PlaybackEngine.nowPlaying.collect { now ->
                val shown = _request.value
                if (now != null && shown != null && previousUrl == shown.url && now.request.url != shown.url) {
                    open(now.request, startPlayback = false)
                }
                previousUrl = now?.request?.url
            }
        }
    }

    /**
     * Shows [request]. Playback starts once the stream info is in, unless the engine is already
     * playing this very video (for example when coming back from the notification).
     */
    fun open(request: VideoRequest, startPlayback: Boolean = true) {
        if (_request.value?.url == request.url && _details.value !is DetailsState.Failed) return
        _request.value = request
        _details.value = StreamRepository.cached(request.serviceId, request.url)
            ?.let { DetailsState.Loaded(it) }
            ?: DetailsState.Loading

        val alreadyPlaying = PlaybackEngine.nowPlaying.value?.request?.url == request.url
        if (startPlayback && !alreadyPlaying) {
            // Don't let the previous video keep talking while the new one loads.
            PlaybackEngine.existingPlayer()?.stop()
        }

        loadDetails(request, startPlayback && !alreadyPlaying)
        loadComments(request)
        observeSubscription(request.serviceId, request.uploaderUrl)
    }

    /** Forgets the current video (the mini player was closed). */
    fun close() {
        detailsJob?.cancel()
        commentsJob?.cancel()
        subscriptionJob?.cancel()
        _request.value = null
        _details.value = DetailsState.Loading
        _comments.value = CommentsUi()
        _subscription.value = SubscriptionUi()
    }

    fun openRelated(item: StreamInfoItem) {
        VideoPage.prefetch(item.serviceId, item.url)
        open(VideoRequest.of(item))
    }

    fun retry() {
        val request = _request.value ?: return
        _details.value = DetailsState.Loading
        loadDetails(request, startPlayback = true)
        if (_comments.value.status == CommentsUi.Status.FAILED) loadComments(request)
    }

    fun retryPlayback() {
        val request = _request.value ?: return
        val info = (_details.value as? DetailsState.Loaded)?.info ?: return
        val position = PlaybackEngine.existingPlayer()?.currentPosition ?: request.startPositionMs
        PlaybackEngine.play(getApplication(), request, info, position, playWhenReady = true)
    }

    fun playIfIdle() {
        val request = _request.value ?: return
        val info = (_details.value as? DetailsState.Loaded)?.info ?: return
        if (PlaybackEngine.nowPlaying.value?.request?.url != request.url) {
            PlaybackEngine.play(getApplication(), request, info, request.startPositionMs, playWhenReady = true)
        }
    }

    private fun loadDetails(request: VideoRequest, startPlayback: Boolean) {
        detailsJob?.cancel()
        detailsJob = viewModelScope.launch {
            runCatching { StreamRepository.load(request.serviceId, request.url) }
                .onSuccess { info ->
                    if (_request.value?.url != request.url) return@onSuccess
                    _details.value = DetailsState.Loaded(info)
                    if (request.uploaderUrl != info.channelUrl) {
                        observeSubscription(info.serviceId, info.channelUrl)
                    }
                    if (startPlayback) {
                        PlaybackEngine.play(
                            getApplication(),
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
        if (!current.known || current.busy) return
        _subscription.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching {
                if (current.subscribed) {
                    host.subscriptions.unsubscribe(info.serviceId, info.channelUrl)
                } else {
                    host.subscriptions.subscribe(info)
                }
            }.onFailure { _subscription.update { it.copy(busy = false) } }
        }
    }

    fun toggleNotifications() {
        val info = (_details.value as? DetailsState.Loaded)?.info ?: return
        val current = _subscription.value
        if (!current.subscribed || current.busy) return
        _subscription.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching {
                host.subscriptions.setNotificationsEnabled(
                    info.serviceId,
                    info.channelUrl,
                    !current.notificationsEnabled
                )
            }.onFailure { _subscription.update { it.copy(busy = false) } }
        }
    }

    // endregion

    // region Comments

    private fun loadComments(request: VideoRequest) {
        commentsJob?.cancel()
        if (!host.preferences.showComments || !supportsComments(request.serviceId)) {
            _comments.value = CommentsUi(status = CommentsUi.Status.HIDDEN)
            return
        }
        _comments.value = CommentsUi(status = CommentsUi.Status.LOADING)
        commentsJob = viewModelScope.launch {
            runCatching { CommentsRepository.firstPage(request.serviceId, request.url) }
                .onSuccess { page ->
                    _comments.value = CommentsUi(
                        status = if (page.disabled) CommentsUi.Status.DISABLED else CommentsUi.Status.LOADED,
                        comments = page.comments,
                        nextPage = page.nextPage,
                        totalCount = page.totalCount
                    )
                }
                .onFailure { _comments.value = CommentsUi(status = CommentsUi.Status.FAILED) }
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
        _comments.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            runCatching { CommentsRepository.more(request.serviceId, request.url, page) }
                .onSuccess { more ->
                    _comments.update {
                        it.copy(
                            comments = (it.comments + more.comments).distinctBy(Comment::id),
                            nextPage = more.nextPage,
                            loadingMore = false
                        )
                    }
                }
                .onFailure { _comments.update { it.copy(loadingMore = false) } }
        }
    }

    /** Loads the first page of replies, or the next one when some are already shown. */
    fun loadReplies(comment: Comment) {
        val request = _request.value ?: return
        val existing = _comments.value.replies[comment.id]
        val page = existing?.nextPage ?: comment.repliesPage ?: return
        if (existing?.loading == true) return
        updateReplies(comment.id) { it.copy(loading = true, failed = false) }
        viewModelScope.launch {
            runCatching { CommentsRepository.more(request.serviceId, request.url, page) }
                .onSuccess { result ->
                    updateReplies(comment.id) {
                        val items = (it.items + result.comments).distinctBy(Comment::id)
                        it.copy(
                            items = items,
                            nextPage = result.nextPage,
                            loading = false,
                            threads = CommentThreading.thread(items)
                        )
                    }
                }
                .onFailure { updateReplies(comment.id) { it.copy(loading = false, failed = true) } }
        }
    }

    fun toggleCollapsed(commentId: String) {
        _comments.update {
            it.copy(collapsed = if (commentId in it.collapsed) it.collapsed - commentId else it.collapsed + commentId)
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
}
