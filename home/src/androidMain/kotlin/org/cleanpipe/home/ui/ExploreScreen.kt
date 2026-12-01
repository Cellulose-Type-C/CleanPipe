package org.cleanpipe.home.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cleanpipe.home.Home
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.CountryPickerSheet
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.theme.UiTheme

/** The Explore tab: calm, SFW categories such as Podcasts, News, Travel, Lofi & Focus, and Channels. */
class ExploreScreen : ComposeScreen() {
    // Tab roots share one ViewModel per process: switching tabs must not rebuild the
    // screen state, which made every switch flash a skeleton and re-subscribe its flows.
    private val viewModel: ExploreViewModel by activityViewModels()

    override val theme: UiTheme
        get() = Home.host.theme

    @Composable
    override fun Content() {
        val host = Home.host
        val videoActions = host.videoActions
        val state by viewModel.state.collectAsStateWithLifecycle()
        var menuFor by remember { mutableStateOf<VideoItem?>(null) }
        var showCountryPicker by rememberSaveable { mutableStateOf(false) }

        ExploreContent(
            state = state,
            search = { host.openSearch(requireActivity()) },
            openCountry = { showCountryPicker = true },
            relaxCountryFilter = { host.country.setCountryFilterMode(CountryFilterMode.PREFER_LOCAL) },
            select = viewModel::select,
            retry = viewModel::retry,
            refresh = viewModel::refresh,
            loadMore = viewModel::loadMore,
            openChannel = { host.openChannel(requireActivity(), it.serviceId, it.url, it.name) },
            videos = VideoRowActions(
                open = { videoActions.open(requireContext(), it) },
                menu = { menuFor = it },
                press = videoActions::prefetch,
                openChannel = { videoActions.openChannel(this, it) }
            )
        )
        if (showCountryPicker && state.country.enabled) {
            CountryPickerSheet(
                state = state.country,
                controller = host.country,
                onDismiss = { showCountryPicker = false }
            )
        }
        VideoMenuSheet(menuFor, this, videoActions, onDismiss = { menuFor = null })
    }
}
