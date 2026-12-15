package org.cleanpipe.search.ui

import org.cleanpipe.search.resources.Res
import org.cleanpipe.search.resources.sp_clear_all
import org.cleanpipe.search.resources.sp_clear_history_body
import org.cleanpipe.search.resources.sp_clear_history_title

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.components.LocalScrollAwayHeader
import org.cleanpipe.ui.components.MotionSpecs
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.cleanpipe.ui.platform.PlatformFragment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cleanpipe.search.Search
import org.cleanpipe.search.ui.sections.EmptyState
import org.cleanpipe.search.ui.sections.ErrorState
import org.cleanpipe.search.ui.sections.FiltersSheet
import org.cleanpipe.search.ui.sections.LoadingState
import org.cleanpipe.search.ui.sections.ResultActions
import org.cleanpipe.search.ui.sections.ResultList
import org.cleanpipe.search.ui.sections.SearchTopBar
import org.cleanpipe.search.ui.sections.SuggestionList
import org.cleanpipe.search.ui.sections.TypeChips
import org.cleanpipe.search.ui.theme.LocalSearchColors
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.components.CountryPickerSheet
import org.cleanpipe.ui.components.CountryPillButton
import org.cleanpipe.ui.theme.colorfulSmokeBackground
import org.cleanpipe.extractor.stream.StreamInfoItem

/** What the screen asks of the fragment around it (navigation and system features). */
internal class ScreenActions(
    val back: () -> Unit,
    /** Submits typed text; the fragment first checks whether it is a link to open directly. */
    val submit: (String) -> Unit,
    val voiceSearch: () -> Unit,
    val loadError: (Throwable) -> Unit,
    val results: ResultActions
)

/**
 * The whole screen: the top bar, then either the suggestions (while typing) or the results with
 * their type chips. The results stay composed under the suggestions, so going back to them keeps
 * the scroll position.
 */
@Composable
internal fun SearchContent(
    viewModel: SearchViewModel,
    voiceSearchAvailable: Boolean,
    actions: ScreenActions,
    videoActions: VideoActions,
    fragment: PlatformFragment
) {
    val colors = LocalSearchColors.current
    val scrollHeader = LocalScrollAwayHeader.current
    val editing by viewModel.editing.collectAsStateWithLifecycle()
    val submitted by viewModel.submitted.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val country by viewModel.country.collectAsStateWithLifecycle()
    val youtubeStyleCards by Search.host.preferences.showSearchAsYoutube.collectAsStateWithLifecycle()

    var showFilters by rememberSaveable { mutableStateOf(false) }
    var showCountryPicker by rememberSaveable { mutableStateOf(false) }
    var confirmClearHistory by rememberSaveable { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<StreamInfoItem?>(null) }
    val resultActions = remember(actions.results) {
        ResultActions(
            openVideo = actions.results.openVideo,
            pressVideo = actions.results.pressVideo,
            videoMenu = { menuFor = it },
            openChannel = actions.results.openChannel,
            openChannelUrl = actions.results.openChannelUrl,
            openPlaylist = actions.results.openPlaylist,
            subscribed = actions.results.subscribed,
            toggleSubscription = actions.results.toggleSubscription
        )
    }

    // Picking a suggestion ends the typing; the keyboard goes with it.
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(editing) {
        if (!editing) keyboard?.hide()
        scrollHeader.locked = editing
        if (editing) scrollHeader.expand()
    }
    DisposableEffect(scrollHeader) {
        onDispose { scrollHeader.locked = false }
    }
    // Always reveal the top search bar when submitting a query or changing filter.
    LaunchedEffect(submitted, filter) {
        scrollHeader.expand()
    }

    // Let the app react to errors it knows how to fix (a reCAPTCHA, for example) once per failure.
    LaunchedEffect(results) {
        (results as? Results.Failed)?.let { actions.loadError(it.error) }
    }

    val hideKeyboardOnScroll = remember(keyboard) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) {
                    keyboard?.hide()
                }
                return Offset.Zero
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .colorfulSmokeBackground(colors.page, colors.isDark)
            .statusBarsPadding()
    ) {
        SearchTopBar(
            query = viewModel.query,
            editing = editing,
            canCancel = editing && submitted.isNotEmpty(),
            voiceSearchAvailable = voiceSearchAvailable,
            onQueryChange = viewModel::updateQuery,
            onSubmit = actions.submit,
            onBack = {
                keyboard?.hide()
                actions.back()
            },
            onCancel = {
                keyboard?.hide()
                if (!viewModel.stopEditing()) actions.back()
            },
            onStartEditing = viewModel::startEditing,
            onClear = viewModel::clearQuery,
            onVoiceSearch = actions.voiceSearch
        )
        Box(Modifier.weight(1f)) {
            if (results != Results.Idle) {
                Column(Modifier.fillMaxSize()) {
                    TypeChips(
                        available = viewModel.availableFilters,
                        selected = filter,
                        country = country,
                        onSelect = viewModel::setFilter,
                        onOpenFilters = { showFilters = true },
                        onOpenCountry = { showCountryPicker = true }
                    )
                    // A new search or filter starts at the top; coming back from a channel does not.
                    val listState = rememberSaveable(submitted, filter, saver = LazyListState.Saver) { LazyListState() }
                    AnimatedContent(
                        targetState = results,
                        contentKey = { it::class },
                        transitionSpec = {
                            fadeIn(MotionSpecs.stateFade(220)) togetherWith fadeOut(MotionSpecs.stateFade(140))
                        },
                        modifier = Modifier.weight(1f),
                        label = "searchResults"
                    ) { state ->
                        when (state) {
                            Results.Idle -> Unit
                            Results.Loading -> LoadingState(youtubeStyleCards = youtubeStyleCards)
                            is Results.Loaded -> ResultList(
                                results = state,
                                countryName = country.displayName,
                                progress = progress,
                                listState = listState,
                                actions = resultActions,
                                youtubeStyleCards = youtubeStyleCards,
                                onSearchInstead = actions.submit,
                                onRelaxCountryFilter = { Search.host.country.setCountryFilterMode(CountryFilterMode.PREFER_LOCAL) },
                                onLoadMore = viewModel::loadMore
                            )
                            is Results.Empty -> EmptyState(
                                query = submitted,
                                suggestion = state.suggestion,
                                filterActive = filter != null,
                                countryName = country.displayName,
                                filteredOutCount = state.filteredOutCount,
                                onSearchInstead = actions.submit,
                                onClearFilters = { viewModel.setFilter(null) },
                                onRelaxCountryFilter = { Search.host.country.setCountryFilterMode(CountryFilterMode.PREFER_LOCAL) }
                            )
                            is Results.Failed -> ErrorState(state.error, viewModel::retry)
                        }
                    }
                }
            }
            Column(Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = editing,
                    enter = fadeIn(MotionSpecs.stateFade(180)) + slideInVertically(MotionSpecs.snappySpring()) { it / 28 },
                    exit = fadeOut(MotionSpecs.stateFade(140)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .colorfulSmokeBackground(colors.page, colors.isDark)
                            .nestedScroll(hideKeyboardOnScroll)
                    ) {
                        if (country.enabled) {
                            Row(
                                horizontalArrangement = Arrangement.Start,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                            ) {
                                CountryPillButton(
                                    state = country,
                                    onClick = { showCountryPicker = true },
                                    compactLabel = false
                                )
                            }
                        }
                        SuggestionList(
                            typed = viewModel.query.text.trim(),
                            suggestions = suggestions,
                            onPick = actions.submit,
                            onInsert = viewModel::insert,
                            onRemove = viewModel::removeFromHistory,
                            onClearAll = { confirmClearHistory = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    if (showFilters) {
        FiltersSheet(
            available = viewModel.availableFilters,
            current = filter,
            onApply = viewModel::setFilter,
            onDismiss = { showFilters = false }
        )
    }

    if (showCountryPicker && country.enabled) {
        CountryPickerSheet(
            state = country,
            controller = Search.host.country,
            onDismiss = { showCountryPicker = false }
        )
    }

    SearchVideoMenuSheet(
        item = menuFor,
        videoActions = videoActions,
        fragment = fragment,
        onDismiss = { menuFor = null }
    )

    if (confirmClearHistory) {
        ConfirmDialog(
            title = stringResource(Res.string.sp_clear_history_title),
            message = stringResource(Res.string.sp_clear_history_body),
            confirmLabel = stringResource(Res.string.sp_clear_all),
            doodle = InfoboxDoodle.HISTORY,
            onConfirm = { viewModel.clearHistory() },
            onDismiss = { confirmClearHistory = false }
        )
    }
}
