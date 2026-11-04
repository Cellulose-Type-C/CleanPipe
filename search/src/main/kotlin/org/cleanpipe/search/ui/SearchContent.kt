package org.cleanpipe.search.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.Fragment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cleanpipe.search.R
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
import org.cleanpipe.ui.VideoActions
import org.schabi.newpipe.extractor.stream.StreamInfoItem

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
    fragment: Fragment
) {
    val colors = LocalSearchColors.current
    val editing by viewModel.editing.collectAsStateWithLifecycle()
    val submitted by viewModel.submitted.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()

    var showFilters by rememberSaveable { mutableStateOf(false) }
    var confirmClearHistory by rememberSaveable { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<StreamInfoItem?>(null) }
    val resultActions = remember(actions.results) {
        ResultActions(
            openVideo = actions.results.openVideo,
            pressVideo = actions.results.pressVideo,
            videoMenu = { menuFor = it },
            openChannel = actions.results.openChannel,
            openPlaylist = actions.results.openPlaylist,
            subscribed = actions.results.subscribed,
            toggleSubscription = actions.results.toggleSubscription
        )
    }

    // Picking a suggestion ends the typing; the keyboard goes with it.
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(editing) {
        if (!editing) keyboard?.hide()
    }

    // Let the app react to errors it knows how to fix (a reCAPTCHA, for example) once per failure.
    LaunchedEffect(results) {
        (results as? Results.Failed)?.let { actions.loadError(it.error) }
    }

    Column(Modifier.fillMaxSize().background(colors.page).statusBarsPadding()) {
        SearchTopBar(
            query = viewModel.query,
            editing = editing,
            voiceSearchAvailable = voiceSearchAvailable,
            onQueryChange = viewModel::updateQuery,
            onSubmit = actions.submit,
            onBack = actions.back,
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
                        onSelect = viewModel::setFilter,
                        onOpenFilters = { showFilters = true }
                    )
                    // A new search or filter starts at the top; coming back from a channel does not.
                    val listState = rememberSaveable(submitted, filter, saver = LazyListState.Saver) { LazyListState() }
                    when (val state = results) {
                        Results.Idle -> Unit
                        Results.Loading -> LoadingState()
                        is Results.Loaded -> ResultList(
                            results = state,
                            progress = progress,
                            listState = listState,
                            actions = resultActions,
                            onSearchInstead = actions.submit,
                            onLoadMore = viewModel::loadMore
                        )
                        is Results.Empty -> EmptyState(
                            query = submitted,
                            suggestion = state.suggestion,
                            filterActive = filter != null,
                            onSearchInstead = actions.submit,
                            onClearFilters = { viewModel.setFilter(null) }
                        )
                        is Results.Failed -> ErrorState(state.error, viewModel::retry)
                    }
                }
            }
            if (editing) {
                SuggestionList(
                    typed = viewModel.query.text.trim(),
                    suggestions = suggestions,
                    onPick = actions.submit,
                    onInsert = viewModel::insert,
                    onRemove = viewModel::removeFromHistory,
                    onClearAll = { confirmClearHistory = true }
                )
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

    SearchVideoMenuSheet(
        item = menuFor,
        videoActions = videoActions,
        fragment = fragment,
        onDismiss = { menuFor = null }
    )

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            containerColor = colors.sheet,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(stringResource(R.string.sp_clear_history_title)) },
            text = { Text(stringResource(R.string.sp_clear_history_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearHistory = false
                    viewModel.clearHistory()
                }) { Text(stringResource(R.string.sp_clear_all), color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearHistory = false }) {
                    Text(stringResource(R.string.sp_cancel), color = colors.textPrimary)
                }
            }
        )
    }
}
