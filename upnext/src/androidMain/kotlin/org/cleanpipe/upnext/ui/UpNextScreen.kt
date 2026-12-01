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
 * The Play Mode tab (replaces Up Next): two sections — Playlists and Songs I listened.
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
            videoActions = host.videoActions
        )
        UpNextContent(state, actions, this)
    }
}
