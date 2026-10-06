package org.cleanpipe.subscriptions.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.theme.UiTheme

/** The Subscriptions tab: the newest videos of the channels the user follows. */
class SubscriptionsScreen : ComposeScreen() {
    private val viewModel: SubscriptionsViewModel by viewModels()

    override val theme: UiTheme
        get() = Subscriptions.host.theme

    override fun onStart() {
        super.onStart()
        viewModel.refreshIfStale()
    }

    @Composable
    override fun Content() {
        val host = Subscriptions.host
        val videoActions = host.videoActions
        val state by viewModel.state.collectAsStateWithLifecycle()
        var menuFor by remember { mutableStateOf<VideoItem?>(null) }

        val actions = SubscriptionsActions(
            search = { host.openSearch(requireActivity()) },
            openChannels = { host.showScreen(requireActivity(), Subscriptions.channelsScreen()) },
            openChannel = { channel ->
                viewModel.markSeen(channel)
                host.openChannel(requireActivity(), channel)
            },
            explore = { host.openExplore(requireActivity()) },
            import = { host.showScreen(requireActivity(), Subscriptions.importScreen()) },
            refresh = viewModel::refresh,
            videos = VideoRowActions(
                open = { videoActions.open(requireContext(), it) },
                menu = { menuFor = it },
                press = videoActions::prefetch,
                openChannel = { videoActions.openChannel(this, it) }
            )
        )
        SubscriptionsContent(state, actions)
        VideoMenuSheet(menuFor, this, videoActions, onDismiss = { menuFor = null })
    }
}
