package org.cleanpipe.library.ui

import androidx.compose.runtime.Composable
import androidx.fragment.app.viewModels
import org.cleanpipe.library.Library
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.theme.UiTheme

/** Everything the user watched, newest first, by day. */
class HistoryScreen : ComposeScreen() {
    private val viewModel: HistoryViewModel by viewModels()

    override val theme: UiTheme
        get() = Library.host.theme

    @Composable
    override fun Content() {
        HistoryTabContent(viewModel, requireActivity(), this, ::goBack)
    }
}
