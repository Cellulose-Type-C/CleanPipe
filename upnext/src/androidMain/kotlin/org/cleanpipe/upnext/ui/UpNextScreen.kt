package org.cleanpipe.upnext.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.upnext.UpNext

/**
 * The Play Mode (PM) tab hosting the Spotify-inspired music hub (Home, Search, Your Library,
 * Playlist/Album Detail, Artist, Listening History, Profile, Settings, Radio & Live Jam links).
 */
class UpNextScreen : ComposeScreen() {
    override val theme: UiTheme
        get() = UpNext.host.theme

    override fun onStart() {
        UpNext.host.start()
        super.onStart()
    }

    override fun onStop() {
        UpNext.host.stop()
        super.onStop()
    }

    @Composable
    override fun Content() {
        val host = UpNext.host
        val state by host.state().collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        val activity = requireActivity()
        val actions = UpNextActions(
            playPlaylist = { host.playPlaylist(activity, it) },
            openPlaylist = { host.openPlaylist(activity, it) },
            createPlaylist = { name -> scope.launch { host.createPlaylist(name) } },
            renamePlaylist = { id, name -> scope.launch { host.renamePlaylist(id, name) } },
            deletePlaylist = { playlist -> scope.launch { host.deletePlaylist(playlist) } },
            playSong = { host.playSong(activity, it) },
            removeSong = { entry -> scope.launch { host.removeSongFromHistory(entry) } },
            openSettings = { host.openSettings(activity) },
            markPlayModeIntroSeen = { host.markPlayModeIntroSeen() },
            markSongsIntroSeen = { host.markSongsIntroSeen() },
            videoActions = host.videoActions,
            search = { query, filter -> host.search(query, filter) },
            loadMoreSearch = { host.loadMoreSearch() },
            clearSearch = { host.clearSearch() },
            deleteSearchHistory = { query -> scope.launch { host.deleteSearchHistory(query) } },
            openLocalPlaylistDetail = { host.openLocalPlaylistDetail(it) },
            openRemotePlaylistDetail = { host.openRemotePlaylistDetail(it) },
            loadMoreCollectionTracks = { host.loadMoreCollectionTracks() },
            openLikedSongsDetail = { host.openLikedSongsDetail() },
            openTopSongsDetail = { host.openTopSongsDetail() },
            closeCollectionDetail = { host.closeCollectionDetail() },
            openArtistDetail = { host.openArtistDetail(it) },
            loadMoreArtistTracks = { host.loadMoreArtistTracks() },
            closeArtistDetail = { host.closeArtistDetail() },
            toggleFollowArtist = { artist -> scope.launch { host.toggleFollowArtist(artist) } },
            playTracks = { tracks, index, shuffle, title ->
                host.playTracks(activity, tracks, index, shuffle, title)
            },
            enqueueTrack = { host.enqueueTrack(activity, it) },
            toggleLovedTrack = { track -> scope.launch { host.toggleLovedTrack(track) } },
            addTrackToPlaylist = { playlistId, track ->
                scope.launch { host.addTrackToPlaylist(activity, playlistId, track) }
            },
            openTrackRadio = { track, artistMode -> host.openTrackRadio(activity, track, artistMode) },
            openCurrentRadio = { artistMode -> host.openCurrentRadio(activity, artistMode) },
            openLiveJam = { host.openLiveJam(activity) },
            openAudioOutput = { host.openAudioOutput(activity) },
            openNowPlaying = { host.openNowPlaying(activity) },
            shareItem = { title, url, thumb -> host.shareItem(activity, title, url, thumb) },
            copyLink = { url -> host.copyLink(activity, url) },
            playlistsGridByDefault = host.playlistsGridByDefault
        )
        UpNextContent(state, actions, this)
    }
}
