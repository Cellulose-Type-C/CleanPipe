package org.cleanpipe.upnext.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cleanpipe.upnext.UpNext
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.theme.UiTheme

/**
 * The Up next tab: the queue of the playing music in full screen. The app's [UpNextHost] keeps it
 * in step with the player while the page is shown.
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
        val actions = UpNextActions(
            select = { host.select(requireActivity(), it) },
            remove = { host.remove(requireActivity(), it) },
            toggleShuffle = host::toggleShuffle,
            cycleRepeat = host::cycleRepeat,
            openPlayMode = { host.openPlayMode(requireActivity()) }
        )
        UpNextContent(state, actions)
    }
}
