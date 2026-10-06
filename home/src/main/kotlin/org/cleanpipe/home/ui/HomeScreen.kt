package org.cleanpipe.home.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cleanpipe.home.Home
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.theme.UiTheme

/** The Home tab. */
class HomeScreen : ComposeScreen() {
    private val viewModel: HomeViewModel by viewModels()

    override val theme: UiTheme
        get() = Home.host.theme

    // Its own bar handling, or a form that should stay put.
    override val hidesHeaderOnScroll: Boolean get() = false

    override fun onStart() {
        super.onStart()
        viewModel.refreshIfStale()
    }

    @Composable
    override fun Content() {
        val host = Home.host
        val videoActions = host.videoActions
        val state by viewModel.state.collectAsStateWithLifecycle()
        var menuFor by remember { mutableStateOf<VideoItem?>(null) }

        val actions = HomeActions(
            search = { host.openSearch(requireActivity()) },
            settings = { host.openSettings(requireActivity()) },
            explore = { host.openExplore(requireActivity()) },
            import = { host.openImport(requireActivity()) },
            setFeedOnHome = viewModel::setFeedOnHome,
            refresh = viewModel::refresh,
            videos = VideoRowActions(
                open = { videoActions.open(requireContext(), it) },
                menu = { menuFor = it },
                press = videoActions::prefetch,
                openChannel = { videoActions.openChannel(this, it) }
            )
        )
        HomeContent(state, actions)
        VideoMenuSheet(menuFor, this, videoActions, onDismiss = { menuFor = null })
    }
}
