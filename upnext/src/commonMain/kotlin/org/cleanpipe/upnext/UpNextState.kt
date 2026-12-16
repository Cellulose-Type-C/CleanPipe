package org.cleanpipe.upnext

import java.time.Instant
import org.cleanpipe.ui.VideoItem

/** One playlist entry shown in Play Mode (Home, Search, Library, Profile). */
data class PlayModePlaylistItem(
    val id: Long,
    val name: String,
    val thumbnailUrl: String? = null,
    val videoCount: Long = -1L,
    val totalDurationSeconds: Long = -1L,
    val isRemote: Boolean = false,
    val serviceId: Int = 0,
    val remoteUrl: String? = null,
    val uploader: String? = null
)

/** One track entry shown in the Play Mode Listening History ("Songs I listened"). */
data class ListenedSongEntry(
    val video: VideoItem,
    val listenedAt: Instant,
    val watchCount: Long = 1L
)

/** A lightweight playable track model used across Play Mode Home, Search, Playlist, and Artist pages. */
data class PlayModeTrackItem(
    val serviceId: Int = 0,
    val url: String,
    val title: String,
    val uploader: String,
    val uploaderUrl: String? = null,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long = -1L,
    val watchCount: Long = 0L
)

/** An artist / channel surfaced inside Play Mode Home, Search, Library, and Profile. */
data class PlayModeArtistItem(
    val serviceId: Int = 0,
    val url: String,
    val name: String,
    val avatarUrl: String? = null,
    val subscriberCount: Long = -1L,
    val verified: Boolean = false
)

/** Kind of collection opened in the Spotify-style Play Mode Playlist / Album Detail page. */
enum class PlayModeCollectionKind { LOCAL_PLAYLIST, REMOTE_PLAYLIST, LIKED_SONGS, TOP_SONGS }

/** State for an opened Play Mode collection (Playlist, Album, Liked Songs, or Top Songs). */
data class PlayModeCollectionDetail(
    val kind: PlayModeCollectionKind,
    val id: String,
    val title: String,
    val subtitle: String = "",
    val creator: String = "",
    val coverUrl: String? = null,
    val serviceId: Int = 0,
    val remoteUrl: String? = null,
    val localPlaylistId: Long? = null,
    val tracks: List<PlayModeTrackItem> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val error: String? = null
)

/** State for an opened Play Mode Artist page. */
data class PlayModeArtistDetail(
    val serviceId: Int = 0,
    val url: String,
    val name: String,
    val avatarUrl: String? = null,
    val bannerUrl: String? = null,
    val subscriberCount: Long = -1L,
    val description: String = "",
    val verified: Boolean = false,
    val subscribed: Boolean = false,
    val tracks: List<PlayModeTrackItem> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val error: String? = null
)

/** Search filter tabs inside Play Mode Search. */
enum class PlayModeSearchFilter { ALL, SONGS, ARTISTS, PLAYLISTS }

/** Live state of the Play Mode Search page. */
data class PlayModeSearchState(
    val query: String = "",
    val filter: PlayModeSearchFilter = PlayModeSearchFilter.ALL,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val error: String? = null,
    val songs: List<PlayModeTrackItem> = emptyList(),
    val artists: List<PlayModeArtistItem> = emptyList(),
    val playlists: List<PlayModePlaylistItem> = emptyList()
)

/** Snapshot of currently playing Play Mode track for highlighting active rows. */
data class PlayModeNowPlaying(
    val trackUrl: String? = null,
    val title: String = "",
    val uploader: String = "",
    val thumbnailUrl: String? = null,
    val playing: Boolean = false
)

/**
 * The Play Mode hub's full state: playlists, listening history, liked songs, followed artists,
 * search results, open detail pages, and live playback/Jam status.
 * Null lists indicate the initial database load is still in progress.
 */
data class UpNextState(
    val playlists: List<PlayModePlaylistItem>? = null,
    val songs: List<ListenedSongEntry>? = null,
    val lovedSongs: List<PlayModeTrackItem> = emptyList(),
    val lovedUrls: Set<String> = emptySet(),
    val artists: List<PlayModeArtistItem> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val search: PlayModeSearchState = PlayModeSearchState(),
    val activeCollection: PlayModeCollectionDetail? = null,
    val activeArtist: PlayModeArtistDetail? = null,
    val nowPlaying: PlayModeNowPlaying = PlayModeNowPlaying(),
    val jamActive: Boolean = false,
    val jamRoomCode: String = "",
    val radioActive: Boolean = false,
    val radioStationName: String = "",
    val historyEnabled: Boolean = true,
    val playModeIntroSeen: Boolean = true,
    val songsIntroSeen: Boolean = true
)
