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

/** The Explore tab: lists YouTube puts together, such as Trending, Music, Gaming and Live. */
class ExploreScreen : ComposeScreen() {
    private val viewModel: ExploreViewModel by viewModels()

    override val theme: UiTheme
        get() = Home.host.theme

    @Composable
    override fun Content() {
        val host = Home.host
        val videoActions = host.videoActions
        val state by viewModel.state.collectAsStateWithLifecycle()
        var menuFor by remember { mutableStateOf<VideoItem?>(null) }

        ExploreContent(
            state = state,
            search = { host.openSearch(requireActivity()) },
            select = viewModel::select,
            retry = viewModel::retry,
            loadMore = viewModel::loadMore,
            openChannel = { host.openChannel(requireActivity(), it.serviceId, it.url, it.name) },
            videos = VideoRowActions(
                open = { videoActions.open(requireContext(), it) },
                menu = { menuFor = it },
                press = videoActions::prefetch,
                openChannel = { videoActions.openChannel(this, it) }
            )
        )
        VideoMenuSheet(menuFor, this, videoActions, onDismiss = { menuFor = null })
    }
}
