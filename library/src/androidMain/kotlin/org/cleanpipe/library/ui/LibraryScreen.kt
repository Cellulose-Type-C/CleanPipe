package org.cleanpipe.library.ui

import androidx.compose.runtime.Composable
import androidx.fragment.app.activityViewModels
import org.cleanpipe.library.Library
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.theme.UiTheme

/** The Library tab: History, Watch later, Loved, playlists, then the app links. */
class LibraryScreen : ComposeScreen() {
    // Tab roots share one ViewModel per process: switching tabs must not rebuild the
    // screen state, which made every switch flash a skeleton and re-subscribe its flows.
    private val viewModel: LibraryViewModel by activityViewModels()

    override val theme: UiTheme
        get() = Library.host.theme

    @Composable
    override fun Content() {
        val host = Library.host
        LibraryTabContent(
            viewModel = viewModel,
            activity = requireActivity(),
            fragment = this,
            onOpenHistory = { host.showScreen(requireActivity(), Library.historyScreen()) },
            onOpenWatchLater = { host.showScreen(requireActivity(), Library.watchLaterScreen()) },
            onOpenLoved = { host.showScreen(requireActivity(), Library.lovedScreen()) },
            onOpenLocalPlaylist = { host.showScreen(requireActivity(), Library.playlistScreen(it)) }
        )
    }
}
