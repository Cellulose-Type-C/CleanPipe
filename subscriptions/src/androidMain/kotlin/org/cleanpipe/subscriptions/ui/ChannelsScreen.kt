package org.cleanpipe.subscriptions.ui

import androidx.compose.runtime.Composable
import androidx.fragment.app.viewModels
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.theme.UiTheme

/** Every channel the user follows, to filter, group, mute or unsubscribe from. */
class ChannelsScreen : ComposeScreen() {
    private val viewModel: ChannelsViewModel by viewModels()

    override val theme: UiTheme
        get() = Subscriptions.host.theme

    @Composable
    override fun Content() {
        val host = Subscriptions.host
        ChannelsTabContent(
            viewModel = viewModel,
            activity = requireActivity(),
            onBack = ::goBack,
            onOpenImport = { host.showScreen(requireActivity(), Subscriptions.importScreen()) },
            onOpenGroup = { host.showScreen(requireActivity(), Subscriptions.groupScreen(it)) }
        )
    }
}
