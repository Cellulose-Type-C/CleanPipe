package org.cleanpipe.home.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.cleanpipe.home.Home
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.components.CountryPickerSheet
import org.cleanpipe.ui.components.ScrollAwayHeader
import org.cleanpipe.ui.components.VideoRowActions
import org.cleanpipe.ui.menu.VideoMenuSheet
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.platform.rememberPlatformContext

/**
 * Multiplatform Home tab composable, shared by Android and Desktop.
 */
@Composable
fun HomeTab(
    activity: PlatformActivity,
    fragment: PlatformFragment,
    onShownKey: Any? = Unit
) {
    val host = Home.host
    val context = rememberPlatformContext()
    val viewModel: HomeViewModel = viewModel { HomeViewModel() }
    LaunchedEffect(onShownKey) {
        viewModel.onShown()
    }
    val videoActions = host.videoActions
    val state by viewModel.state.collectAsStateWithLifecycle()
    val survey by viewModel.survey.collectAsStateWithLifecycle()
    val country by viewModel.country.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<VideoItem?>(null) }

    val actions = HomeActions(
        search = { host.openSearch(activity) },
        relaxCountryFilter = { host.country.setCountryFilterMode(CountryFilterMode.PREFER_LOCAL) },
        settings = { host.openSettings(activity) },
        explore = { host.openExplore(activity) },
        turnOn = viewModel::turnOn,
        startSetup = viewModel::startSetup,
        editInterests = viewModel::editInterests,
        useSavedInterests = viewModel::useSavedInterests,
        turnOff = viewModel::turnOff,
        resetInterests = viewModel::resetInterests,
        dismissLegacyNotice = viewModel::dismissLegacyNotice,
        openSubscriptions = { host.openSubscriptions(activity) },
        refresh = viewModel::refresh,
        loadMore = viewModel::loadMore,
        videos = VideoRowActions(
            open = { videoActions.open(context, it) },
            menu = { menuFor = it },
            press = videoActions::prefetch,
            openChannel = { videoActions.openChannel(fragment, it) }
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
    VideoMenuSheet(menuFor, fragment, videoActions, onDismiss = { menuFor = null })
}

/**
 * Multiplatform Explore tab composable, shared by Android and Desktop.
 */
@Composable
fun ExploreTab(
    activity: PlatformActivity,
    fragment: PlatformFragment
) {
    val host = Home.host
    val context = rememberPlatformContext()
    val viewModel: ExploreViewModel = viewModel {
        ExploreViewModel(runCatching { createSavedStateHandle() }.getOrElse { SavedStateHandle() })
    }
    val videoActions = host.videoActions
    val state by viewModel.state.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<VideoItem?>(null) }
    var showCountryPicker by rememberSaveable { mutableStateOf(false) }

    ScrollAwayHeader(enabled = true) {
        ExploreContent(
            state = state,
            search = { host.openSearch(activity) },
            openCountry = { showCountryPicker = true },
            relaxCountryFilter = { host.country.setCountryFilterMode(CountryFilterMode.PREFER_LOCAL) },
            select = viewModel::select,
            retry = viewModel::retry,
            loadMore = viewModel::loadMore,
            openChannel = { host.openChannel(activity, it.serviceId, it.url, it.name) },
            videos = VideoRowActions(
                open = { videoActions.open(context, it) },
                menu = { menuFor = it },
                press = videoActions::prefetch,
                openChannel = { videoActions.openChannel(fragment, it) }
            )
        )
    }
    if (showCountryPicker && state.country.enabled) {
        CountryPickerSheet(
            state = state.country,
            controller = host.country,
            onDismiss = { showCountryPicker = false }
        )
    }
    VideoMenuSheet(menuFor, fragment, videoActions, onDismiss = { menuFor = null })
}
