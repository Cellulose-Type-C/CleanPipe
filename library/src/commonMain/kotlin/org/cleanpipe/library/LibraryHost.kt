package org.cleanpipe.library

import java.time.Instant
import kotlinx.coroutines.flow.Flow
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.theme.UiTheme

/**
 * Everything the Library needs from the app it lives in. The pages never touch app classes
 * directly; the app implements this on top of its own storage and screens.
 */
interface LibraryHost {
    val theme: UiTheme
    val videoActions: VideoActions
    val history: WatchHistory
    val playlists: Playlists
    val loved: LovedVideos

    /** Shows one of the Library's pages on top of the current one, so Back returns. */
    fun showScreen(activity: PlatformActivity, screen: PlatformFragment)

    fun openSearch(activity: PlatformActivity)

    fun openDownloads(activity: PlatformActivity)

    fun openSettings(activity: PlatformActivity)

    fun openAbout(activity: PlatformActivity)

    /** Opens a playlist the user bookmarked from YouTube. */
    fun openRemotePlaylist(activity: PlatformActivity, serviceId: Int, url: String, name: String)
}

/** The videos the user watched. */
interface WatchHistory {
    /** Each watched video once, the most recently watched first, and again on every change. */
    fun entries(): Flow<List<HistoryEntry>>

    /** Whether the app keeps a watch history at all (a setting). */
    val isEnabled: Boolean

    suspend fun remove(entry: HistoryEntry)

    suspend fun clear()
}

/** A watched video. [VideoItem.localId] is the app's id of the stream. */
data class HistoryEntry(val video: VideoItem, val watchedAt: Instant)

/** The videos the user loved from Play mode. */
interface LovedVideos {
    /** Each loved video once, most recently loved first, and again on every change. */
    fun entries(): Flow<List<VideoItem>>

    /** Whether the video at [url] is loved, and again on every change. */
    fun isLoved(url: String): Flow<Boolean>

    /** Adds or removes [video]; returns whether it is loved afterwards. */
    suspend fun toggle(video: VideoItem): Boolean

    /** Removes the entry [video] (as given by [entries]). */
    suspend fun remove(video: VideoItem)

    suspend fun clear()
}

/** The user's playlists: their own (kept on the device) and the ones bookmarked from YouTube. */
interface Playlists {
    /** All playlists except Watch later and Loved videos, in the user's order, on every change. */
    fun all(): Flow<List<PlaylistSummary>>

    /** The id of the Watch later playlist, which is created the first time it's asked for. */
    suspend fun watchLaterId(): Long

    /** One local playlist; null once it is deleted. */
    fun summary(playlistId: Long): Flow<PlaylistSummary?>

    /**
     * The videos of a local playlist in order, with how far each was watched. Their
     * [VideoItem.localId] is the entry's position in the playlist, which tells duplicates apart.
     */
    fun videos(playlistId: Long): Flow<List<VideoItem>>

    /** Makes an empty playlist and returns its id. */
    suspend fun create(name: String): Long

    suspend fun rename(playlistId: Long, name: String)

    suspend fun delete(playlistId: Long)

    /** Removes the entry [video] (as given by [videos]) from the playlist. */
    suspend fun remove(playlistId: Long, video: VideoItem)

    /** Removes every entry watched to the end; returns how many there were. */
    suspend fun removeWatched(playlistId: Long): Int

    suspend fun removeAll(playlistId: Long)

    /** Uses [video]'s thumbnail as the playlist's cover from now on. */
    suspend fun setCover(playlistId: Long, video: VideoItem)

    /** A link that opens the playlist's videos on YouTube (its last 50, as many as YouTube takes). */
    suspend fun shareLink(playlistId: Long): String

    /** Forgets a bookmarked YouTube playlist. */
    suspend fun removeBookmark(bookmarkId: Long)
}

/** A playlist as the Library lists it. */
data class PlaylistSummary(
    val id: Long,
    val name: String,
    val thumbnailUrl: String?,
    /** Negative when unknown (a bookmark that never said). */
    val videoCount: Long,
    /** Set for a playlist bookmarked from YouTube; null for the user's own. */
    val bookmark: Bookmark? = null
)

/** Where a bookmarked playlist lives. */
data class Bookmark(val serviceId: Int, val url: String, val uploader: String?)
