package org.cleanpipe.home.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cleanpipe.home.Home
import org.cleanpipe.ui.ComposeScreen
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.theme.UiTheme

/** The Home tab. */
class HomeScreen : ComposeScreen() {
    // Tab roots share one ViewModel per process: switching tabs must not rebuild the
    // screen state, which made every switch flash a skeleton and re-subscribe its flows.
    private val viewModel: HomeViewModel by activityViewModels()

    override val theme: UiTheme
        get() = Home.host.theme

    // Its own bar handling, or a form that should stay put.
    override val hidesHeaderOnScroll: Boolean get() = false

    override fun onStart() {
        super.onStart()
        viewModel.onShown()
    }

    @Composable
    override fun Content() {
        val host = Home.host
        val videoActions = host.videoActions
        val state by viewModel.state.collectAsStateWithLifecycle()
        val survey by viewModel.survey.collectAsStateWithLifecycle()
        val country by viewModel.country.collectAsStateWithLifecycle()
        var menuFor by remember { mutableStateOf<VideoItem?>(null) }

        val actions = HomeActions(
            search = { host.openSearch(requireActivity()) },
            relaxCountryFilter = { host.country.setCountryFilterMode(CountryFilterMode.PREFER_LOCAL) },
            settings = { host.openSettings(requireActivity()) },
            explore = { host.openExplore(requireActivity()) },
            turnOn = viewModel::turnOn,
            startSetup = viewModel::startSetup,
            editInterests = viewModel::editInterests,
            useSavedInterests = viewModel::useSavedInterests,
            turnOff = viewModel::turnOff,
            resetInterests = viewModel::resetInterests,
            dismissLegacyNotice = viewModel::dismissLegacyNotice,
            openSubscriptions = { host.openSubscriptions(requireActivity()) },
            refresh = viewModel::refresh,
            loadMore = viewModel::loadMore,
            videos = VideoRowActions(
                open = { videoActions.open(requireContext(), it) },
                menu = { menuFor = it },
                press = videoActions::prefetch,
                openChannel = { videoActions.openChannel(this, it) }
            ),
            survey = SurveyActions(
                selectBroad = viewModel::surveySelectBroad,
                search = viewModel::surveySearch,
                moreInterests = viewModel::surveyShowMore,
                toggleArea = viewModel::surveyToggleArea,
                allAreas = viewModel::surveyAllAreas,
                toggleTopic = viewModel::surveyToggleTopic,
                allTopics = viewModel::surveyAllTopics,
                phrase = viewModel::surveyPhrase,
                next = viewModel::surveyNext,
                back = viewModel::surveyBack,
                removePath = viewModel::surveyRemovePath,
                addAnother = viewModel::surveyAddAnother,
                confirm = viewModel::surveyConfirm,
                cancel = viewModel::surveyCancel
            )
        )
        HomeContent(state, survey, country, actions)
        VideoMenuSheet(menuFor, this, videoActions, onDismiss = { menuFor = null })
    }
}
