package org.cleanpipe.library.ui

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.fragment.app.viewModels
import org.cleanpipe.library.Library
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.theme.UiTheme

/** Watch later, Loved videos, or one of the user's own playlists: its videos and the ways to play them. */
class PlaylistScreen : ComposeScreen() {
    private val viewModel: PlaylistViewModel by viewModels()

    override val theme: UiTheme
        get() = Library.host.theme

    @Composable
    override fun Content() {
        PlaylistTabContent(viewModel, this, ::goBack, ::close)
    }

    companion object {
        internal fun watchLater() = PlaylistScreen().apply {
            arguments = Bundle().apply { putBoolean(PlaylistViewModel.ARG_WATCH_LATER, true) }
        }

        internal fun loved() = PlaylistScreen().apply {
            arguments = Bundle().apply { putBoolean(PlaylistViewModel.ARG_LOVED, true) }
        }

        internal fun playlist(playlistId: Long) = PlaylistScreen().apply {
            arguments = Bundle().apply { putLong(PlaylistViewModel.ARG_PLAYLIST_ID, playlistId) }
        }
    }
}
