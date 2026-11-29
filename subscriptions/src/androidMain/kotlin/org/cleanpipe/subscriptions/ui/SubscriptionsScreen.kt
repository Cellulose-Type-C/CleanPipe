package org.cleanpipe.subscriptions.ui

import androidx.compose.runtime.Composable
import androidx.fragment.app.activityViewModels
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.theme.UiTheme

/** The Subscriptions tab: the newest videos of the channels the user follows. */
class SubscriptionsScreen : ComposeScreen() {
    private val viewModel: SubscriptionsViewModel by activityViewModels()

    override val theme: UiTheme
        get() = Subscriptions.host.theme

    override fun onStart() {
        super.onStart()
        viewModel.refreshIfStale()
    }

    @Composable
    override fun Content() {
        val host = Subscriptions.host
        SubscriptionsTabContent(
            viewModel = viewModel,
            activity = requireActivity(),
            fragment = this,
            onOpenChannels = { host.showScreen(requireActivity(), Subscriptions.channelsScreen()) },
            onOpenImport = { host.showScreen(requireActivity(), Subscriptions.importScreen()) }
        )
    }
}
