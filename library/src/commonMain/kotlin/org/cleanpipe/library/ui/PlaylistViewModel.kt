package org.cleanpipe.library.ui

import org.cleanpipe.ui.platform.PlatformLog
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.cleanpipe.library.Library
import org.cleanpipe.library.PlaylistSummary
import org.cleanpipe.ui.VideoItem

internal data class PlaylistPageState(
    val isWatchLater: Boolean,
    val isLoved: Boolean,
    /** Null for Watch later and Loved videos, or while loading. */
    val summary: PlaylistSummary?,
    /** Null while loading. */
    val videos: List<VideoItem>?,
    val totalSeconds: Long
)

/** Watch later, Loved videos or one of the user's own playlists. */
internal class PlaylistViewModel(savedState: SavedStateHandle) : ViewModel() {
    private val host = Library.host
    private val isWatchLater: Boolean = savedState[ARG_WATCH_LATER] ?: false
    private val isLoved: Boolean = savedState[ARG_LOVED] ?: false
    private val playlistId = MutableStateFlow(savedState.get<Long>(ARG_PLAYLIST_ID)?.takeIf { it >= 0 })

    /** Set once the playlist is gone (deleted here or elsewhere), so the page can close. */
    private val _gone = MutableStateFlow(false)
    val gone: StateFlow<Boolean> = _gone.asStateFlow()

    init {
        if (isWatchLater) act("find Watch later") { playlistId.value = host.playlists.watchLaterId() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val summary: Flow<PlaylistSummary?> = (if (isWatchLater || isLoved) {
        flowOf(null)
    } else {
        playlistId.filterNotNull().flatMapLatest { id ->
            host.playlists.summary(id).map { summary ->
                if (summary == null) _gone.value = true
                summary
            }
        }
    }).onStart { emit(null) }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val videos: Flow<List<VideoItem>?> = if (isLoved) {
        host.loved.entries()
            .map<List<VideoItem>, List<VideoItem>?> { it }
            .onStart { emit(null) }
            .catch { error ->
                PlatformLog.w(TAG, "Could not load Loved videos", error)
                emit(emptyList())
            }
    } else {
        playlistId.filterNotNull()
            .flatMapLatest { id -> host.playlists.videos(id) }
            .map<List<VideoItem>, List<VideoItem>?> { it }
            .onStart { emit(null) }
            .catch { error ->
                PlatformLog.w(TAG, "Could not load the playlist", error)
                emit(emptyList())
            }
    }

    val state: StateFlow<PlaylistPageState> = combine(summary, videos) { summary, videos ->
        PlaylistPageState(
            isWatchLater,
            isLoved,
            summary,
            videos,
            videos.orEmpty().sumOf { it.durationSeconds.coerceAtLeast(0) }
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        PlaylistPageState(isWatchLater, isLoved, null, null, 0)
    )

    fun rename(name: String) = withId("rename the playlist") { host.playlists.rename(it, name) }

    fun delete() = withId("delete the playlist") {
        host.playlists.delete(it)
        _gone.value = true
    }

    fun remove(video: VideoItem) {
        if (isLoved) {
            act("remove a loved video") { host.loved.remove(video) }
        } else {
            withId("remove a video") { host.playlists.remove(it, video) }
        }
    }

    fun removeWatched() = withId("remove watched videos") { host.playlists.removeWatched(it) }

    fun removeAll() {
        if (isLoved) {
            act("clear Loved videos") { host.loved.clear() }
        } else {
            withId("clear the playlist") { host.playlists.removeAll(it) }
        }
    }

    /** Prepares the playlist's link, then hands it to [send]. */
    fun share(send: (String) -> Unit) = withId("share the playlist") { send(host.playlists.shareLink(it)) }

    fun setCover(video: VideoItem) = withId("change the cover") { host.playlists.setCover(it, video) }

    private fun withId(what: String, block: suspend (Long) -> Unit) {
        val id = playlistId.value ?: return
        act(what) { block(id) }
    }

    private fun act(what: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlatformLog.w(TAG, "Could not $what", e)
            }
        }
    }

    companion object {
        private const val TAG = "PlaylistViewModel"
        private const val STOP_TIMEOUT_MS = 5_000L

        const val ARG_PLAYLIST_ID = "playlist_id"
        const val ARG_WATCH_LATER = "watch_later"
        const val ARG_LOVED = "loved"
    }
}
