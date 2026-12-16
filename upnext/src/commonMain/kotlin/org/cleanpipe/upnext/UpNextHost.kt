package org.cleanpipe.upnext

import kotlinx.coroutines.flow.StateFlow
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.theme.UiTheme

/**
 * What the app gives the Play Mode hub: playlists, listened songs, liked songs, artists, live
 * music search, detail loaders, playback, Radio, and Live Jam bridges.
 *
 * [start] and [stop] come from the screen's lifecycle, so observations run while visible.
 */
interface UpNextHost {
    val theme: UiTheme
    val videoActions: VideoActions

    /**
     * Layout the Play Mode library starts in. The library pages can still show their own toggle,
     * but they open in this layout instead of always listing.
     */
    val playlistsGridByDefault: Boolean
        get() = false

    fun state(): StateFlow<UpNextState>

    fun start()

    fun stop()

    fun playPlaylist(activity: PlatformActivity, playlist: PlayModePlaylistItem)

    fun openPlaylist(activity: PlatformActivity, playlist: PlayModePlaylistItem)

    suspend fun createPlaylist(name: String)

    suspend fun renamePlaylist(playlistId: Long, name: String)

    suspend fun deletePlaylist(playlist: PlayModePlaylistItem)

    fun playSong(activity: PlatformActivity, song: ListenedSongEntry)

    suspend fun removeSongFromHistory(entry: ListenedSongEntry)

    fun openSettings(activity: PlatformActivity)

    fun markPlayModeIntroSeen() {}

    fun markSongsIntroSeen() {}

    // --- Play Mode Spotify-alternative hub actions ---

    fun search(query: String, filter: PlayModeSearchFilter = PlayModeSearchFilter.ALL) {}

    fun loadMoreSearch() {}

    fun clearSearch() {}

    suspend fun deleteSearchHistory(query: String) {}

    fun openLocalPlaylistDetail(playlist: PlayModePlaylistItem) {}

    fun openRemotePlaylistDetail(playlist: PlayModePlaylistItem) {}

    fun loadMoreCollectionTracks() {}

    fun openLikedSongsDetail() {}

    fun openTopSongsDetail() {}

    fun closeCollectionDetail() {}

    fun openArtistDetail(artist: PlayModeArtistItem) {}

    fun loadMoreArtistTracks() {}

    fun closeArtistDetail() {}

    suspend fun toggleFollowArtist(artist: PlayModeArtistDetail) {}

    fun playTracks(
        activity: PlatformActivity,
        tracks: List<PlayModeTrackItem>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        queueTitle: String = ""
    ) {}

    fun enqueueTrack(activity: PlatformActivity, track: PlayModeTrackItem) {}

    suspend fun toggleLovedTrack(track: PlayModeTrackItem) {}

    suspend fun addTrackToPlaylist(activity: PlatformActivity, playlistId: Long, track: PlayModeTrackItem) {}

    fun openTrackRadio(activity: PlatformActivity, track: PlayModeTrackItem, artistMode: Boolean = false) {}

    fun openCurrentRadio(activity: PlatformActivity, artistMode: Boolean = false) {}

    fun openLiveJam(activity: PlatformActivity) {}

    fun openAudioOutput(activity: PlatformActivity) {}

    fun openNowPlaying(activity: PlatformActivity) {}

    fun shareItem(activity: PlatformActivity, title: String, url: String, thumbnailUrl: String? = null) {}

    fun copyLink(activity: PlatformActivity, url: String) {}
}
