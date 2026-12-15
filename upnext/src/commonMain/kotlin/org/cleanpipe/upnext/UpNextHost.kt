package org.cleanpipe.upnext

import kotlinx.coroutines.flow.StateFlow
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.theme.UiTheme

/**
 * What the app gives the Play Mode tab: playlists, listened songs, and actions on them.
 *
 * [start] and [stop] come from the screen's lifecycle, so observations run while visible.
 */
interface UpNextHost {
    val theme: UiTheme
    val videoActions: VideoActions

    /**
     * Layout the playlists section starts in. The screen keeps its own list/grid toggle, but it
     * opens in this layout instead of always listing.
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
}
