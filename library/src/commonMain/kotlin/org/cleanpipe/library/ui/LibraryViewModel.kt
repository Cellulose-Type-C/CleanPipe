package org.cleanpipe.library.ui

import org.cleanpipe.ui.platform.PlatformLog
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.cleanpipe.library.HistoryEntry
import org.cleanpipe.library.Library
import org.cleanpipe.library.PlaylistSummary
import org.cleanpipe.ui.VideoItem

/** The Library tab: a shelf of each list, then the playlists. Null parts are still loading. */
internal data class LibraryState(
    val historyEnabled: Boolean,
    val history: List<HistoryEntry>?,
    val watchLater: List<VideoItem>?,
    val loved: List<VideoItem>?,
    val playlists: List<PlaylistSummary>?
)

internal class LibraryViewModel : ViewModel() {
    private val host = Library.host

    @OptIn(ExperimentalCoroutinesApi::class)
    private val watchLater = flow { emit(host.playlists.watchLaterId()) }
        .flatMapLatest { id -> host.playlists.videos(id) }
        .loadingAsNull("Watch later")

    private val history = host.history.entries()
        .map { entries -> entries.take(SHELF_SIZE) }
        .loadingAsNull("history")

    private val loved = host.loved.entries().loadingAsNull("loved videos")

    private val playlists = host.playlists.all().loadingAsNull("playlists")

    val state: StateFlow<LibraryState> = combine(
        history,
        watchLater,
        loved,
        playlists
    ) { history, watchLater, loved, playlists ->
        LibraryState(host.history.isEnabled, history, watchLater, loved, playlists)
    }.stateIn(
        viewModelScope,
        SharingStarted.Lazily,
        LibraryState(
            historyEnabled = true,
            history = null,
            watchLater = null,
            loved = null,
            playlists = null
        )
    )

    fun createPlaylist(name: String) = act("create a playlist") { host.playlists.create(name) }

    fun renamePlaylist(playlistId: Long, name: String) = act("rename a playlist") { host.playlists.rename(playlistId, name) }

    fun deletePlaylist(playlistId: Long) = act("delete a playlist") { host.playlists.delete(playlistId) }

    fun removeBookmark(bookmarkId: Long) = act("remove a bookmark") { host.playlists.removeBookmark(bookmarkId) }

    fun removeFromHistory(entry: HistoryEntry) = act("remove a video from the history") { host.history.remove(entry) }

    fun removeFromLoved(video: VideoItem) = act("remove a loved video") { host.loved.remove(video) }

    fun clearWatchLater() = act("clear Watch later") { host.playlists.removeAll(host.playlists.watchLaterId()) }

    fun clearLoved() = act("clear loved videos") { host.loved.clear() }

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

    /** Starts with null (still loading); a failure shows as an empty list rather than loading forever. */
    private fun <E> Flow<List<E>>.loadingAsNull(what: String): Flow<List<E>?> = map<List<E>, List<E>?> { it }
        .onStart { emit(null) }
        .catch { error ->
            PlatformLog.w(TAG, "Could not load $what", error)
            emit(emptyList())
        }

    companion object {
        private const val TAG = "LibraryViewModel"
        private const val STOP_TIMEOUT_MS = 5_000L

        /** How many videos a shelf shows before "View all". */
        const val SHELF_SIZE = 12
    }
}
