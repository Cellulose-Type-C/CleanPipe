package org.cleanpipe.search.ui

import org.cleanpipe.ui.platform.PlatformLog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.cleanpipe.search.Search
import org.cleanpipe.search.data.ContentFilters
import org.cleanpipe.search.data.SearchRepository
import org.cleanpipe.ui.CountryFilterResult
import org.cleanpipe.ui.CountryLocationState
import org.cleanpipe.extractor.InfoItem
import org.cleanpipe.extractor.Page
import org.cleanpipe.extractor.channel.ChannelInfoItem
import org.cleanpipe.extractor.stream.StreamInfoItem

/** One row of the suggestions list. */
internal data class Suggestion(val text: String, val fromHistory: Boolean)

/** What the results part of the screen shows. */
internal sealed interface Results {
    /** Nothing searched yet. */
    data object Idle : Results

    data object Loading : Results

    data class Loaded(
        val items: List<InfoItem>,
        val nextPage: Page?,
        val loadingMore: Boolean = false,
        val loadMoreFailed: Boolean = false,
        /** A spelling the service suggests instead, or null. */
        val suggestion: String? = null,
        /** True when the results are already for [suggestion] rather than the typed query. */
        val corrected: Boolean = false,
        val filteredOutCount: Int = 0
    ) : Results

    data class Empty(val suggestion: String?, val filteredOutCount: Int = 0) : Results

    data class Failed(val error: Throwable) : Results
}

/**
 * State of one search screen: the text being typed, the suggestions for it, and the results of
 * the last submitted query with its paging and filter.
 */
@OptIn(FlowPreview::class)
internal class SearchViewModel(private val saved: SavedStateHandle) : ViewModel() {
    private val host get() = Search.host

    val serviceId: Int = saved[ARG_SERVICE_ID] ?: 0

    /** Content filters the service offers ("videos", "channels", …), without "all". */
    val availableFilters: List<String> = ContentFilters.available(serviceId)

    /** The text in the search field. Compose state, so typing never waits for a flow. */
    var query by mutableStateOf(TextFieldValue(saved.get<String>(ARG_QUERY).orEmpty()))
        private set

    /** The query of the results on screen. */
    private val _submitted = MutableStateFlow(saved.get<String>(ARG_QUERY).orEmpty())
    val submitted: StateFlow<String> = _submitted.asStateFlow()

    /** True while the user is typing: the suggestions cover the results. */
    private val _editing = MutableStateFlow(_submitted.value.isEmpty())
    val editing: StateFlow<Boolean> = _editing.asStateFlow()

    /** The active content filter, or null for everything. */
    private val _filter = MutableStateFlow<String?>(saved[KEY_FILTER])
    val filter: StateFlow<String?> = _filter.asStateFlow()

    private val _results = MutableStateFlow<Results>(Results.Idle)
    val results: StateFlow<Results> = _results.asStateFlow()

    private val _suggestions = MutableStateFlow<List<Suggestion>>(emptyList())
    val suggestions: StateFlow<List<Suggestion>> = _suggestions.asStateFlow()

    /** How far each listed video has been watched (0..1), by URL. */
    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()

    /** Bumped whenever the history or country changes, so the suggestions reload. */
    private val historyVersion = MutableStateFlow(0)

    val country: StateFlow<CountryLocationState> = host.country.countryState

    private val subscriptionStates = HashMap<String, StateFlow<Boolean?>>()
    private val togglingSubscriptions = HashSet<String>()
    private var searchJob: Job? = null
    private var progressJob: Job? = null

    init {
        viewModelScope.launch {
            combine(snapshotFlow { query.text.trim() }.distinctUntilChanged(), _editing, historyVersion) { text, editing, _ ->
                // Nothing to suggest while the results are shown; editing again reloads.
                text.takeIf { editing }
            }
                // History alone is instant; only wait for a pause in typing before asking the network.
                .debounce { if (it.isNullOrEmpty()) 0L else SUGGESTION_DELAY_MS }
                .collectLatest { text -> if (text != null) loadSuggestions(text) }
        }
        viewModelScope.launch {
            host.country.countryState
                .map { listOf(it.enabled, it.effectiveCode, it.mode.prefValue, it.matchLanguage, it.anonymousSearch) }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    historyVersion.update { v -> v + 1 }
                    if (_submitted.value.isNotEmpty()) runSearch()
                }
        }
        if (_submitted.value.isNotEmpty()) runSearch()
    }

    // region Typing

    fun updateQuery(value: TextFieldValue) {
        query = value
    }

    /** Puts [text] in the field to keep typing from there (the ↖ button of a suggestion). */
    fun insert(text: String) {
        query = TextFieldValue(text, TextRange(text.length))
    }

    fun clearQuery() {
        query = TextFieldValue()
        _editing.value = true
    }

    fun startEditing() {
        query = query.copy(selection = TextRange(query.text.length))
        _editing.value = true
    }

    /**
     * Leaves the suggestions and goes back to the results on screen, if there are any. Returns
     * false when there is nothing to go back to (the screen should close instead).
     */
    fun stopEditing(): Boolean {
        if (!_editing.value || _submitted.value.isEmpty()) return false
        _editing.value = false
        insert(_submitted.value)
        return true
    }

    // endregion

    // region Searching

    fun search(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        insert(trimmed)
        _editing.value = false
        _submitted.value = trimmed
        saved[ARG_QUERY] = trimmed
        viewModelScope.launch {
            attempt { host.history.record(serviceId, trimmed) }
            historyVersion.update { it + 1 }
        }
        runSearch()
    }

    fun setFilter(filter: String?) {
        if (_filter.value == filter) return
        _filter.value = filter
        saved[KEY_FILTER] = filter
        if (_submitted.value.isNotEmpty()) runSearch()
    }

    fun retry() {
        if (_submitted.value.isNotEmpty()) runSearch()
    }

    private fun runSearch() {
        searchJob?.cancel()
        progressJob?.cancel()
        progressJob = null
        _results.value = Results.Loading
        _progress.value = emptyMap()
        val text = _submitted.value
        val filter = _filter.value
        searchJob = viewModelScope.launch {
            attempt { SearchRepository.search(serviceId, text, filter) }
                .onSuccess { result ->
                    var combinedRaw = result.page.items.distinctBy(::itemKey)
                    var nextPage = result.page.nextPage
                    var filtered = attempt { host.filterResultsForCountry(serviceId, text, filter, combinedRaw) }
                        .getOrElse { CountryFilterResult(combinedRaw) }
                    val fallbackPage = nextPage
                    if (filtered.items.isEmpty() && fallbackPage != null && combinedRaw.isNotEmpty()) {
                        attempt { SearchRepository.more(serviceId, text, filter, fallbackPage) }
                            .onSuccess { extra ->
                                combinedRaw = (combinedRaw + extra.items).distinctBy(::itemKey)
                                nextPage = extra.nextPage
                                filtered = attempt { host.filterResultsForCountry(serviceId, text, filter, combinedRaw) }
                                    .getOrElse { CountryFilterResult(combinedRaw) }
                            }
                    }
                    _results.value = if (filtered.items.isEmpty()) {
                        Results.Empty(result.suggestion, filtered.filteredOutCount)
                    } else {
                        Results.Loaded(
                            filtered.items,
                            nextPage,
                            suggestion = result.suggestion,
                            corrected = result.corrected,
                            filteredOutCount = filtered.filteredOutCount
                        )
                    }
                    loadProgress(filtered.items)
                }
                .onFailure { _results.value = Results.Failed(it) }
        }
    }

    /** Loads the next page, when the list nears its end. */
    fun loadMore() {
        val current = _results.value as? Results.Loaded ?: return
        val page = current.nextPage ?: return
        if (current.loadingMore) return
        _results.value = current.copy(loadingMore = true, loadMoreFailed = false)
        val text = _submitted.value
        val filter = _filter.value
        searchJob = viewModelScope.launch {
            attempt { SearchRepository.more(serviceId, text, filter, page) }
                .onSuccess { more ->
                    val filtered = attempt { host.filterResultsForCountry(more.items) }
                        .getOrElse { CountryFilterResult(more.items) }
                    var added = emptyList<InfoItem>()
                    _results.update { state ->
                        if (state !is Results.Loaded) return@update state
                        val known = state.items.mapTo(HashSet(), ::itemKey)
                        added = filtered.items.filter { known.add(itemKey(it)) }
                        state.copy(
                            items = state.items + added,
                            nextPage = more.nextPage,
                            loadingMore = false,
                            filteredOutCount = state.filteredOutCount + filtered.filteredOutCount
                        )
                    }
                    loadProgress(added)
                }
                .onFailure { error ->
                    PlatformLog.w(TAG, "Could not load more results", error)
                    _results.update { (it as? Results.Loaded)?.copy(loadingMore = false, loadMoreFailed = true) ?: it }
                }
        }
    }

    private fun loadProgress(items: List<InfoItem>) {
        val streams = items.filterIsInstance<StreamInfoItem>()
        if (streams.isEmpty()) return
        val activeQuery = _submitted.value
        val activeFilter = _filter.value
        progressJob = viewModelScope.launch {
            attempt { host.history.watchProgress(streams) }
                .onSuccess { found ->
                    if (found.isNotEmpty() && _submitted.value == activeQuery && _filter.value == activeFilter) {
                        _progress.update { it + found }
                    }
                }
        }
    }

    // endregion

    // region Suggestions and history

    private suspend fun loadSuggestions(text: String) {
        val preferences = host.preferences
        val remoteWanted = preferences.showRemoteSuggestions && text.isNotEmpty()
        val history = if (preferences.showHistorySuggestions) {
            // A few matching past searches above the service's suggestions; all of them when idle.
            attempt { host.history.matching(text, if (remoteWanted) HISTORY_WITH_REMOTE else HISTORY_ALONE) }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val fromHistory = history.map { Suggestion(it, fromHistory = true) }
        if (!remoteWanted) {
            _suggestions.value = fromHistory
            return
        }
        // Keep still-matching remote suggestions visible while the next batch arrives so the list
        // doesn't collapse and jump on every keystroke.
        val historyLower = history.mapTo(HashSet()) { it.lowercase() }
        val retainedRemote = _suggestions.value.filter {
            !it.fromHistory && it.text.contains(text, ignoreCase = true) && it.text.lowercase() !in historyLower
        }
        _suggestions.value = fromHistory + retainedRemote

        attempt { SearchRepository.suggestions(serviceId, text) }
            .onSuccess { remote ->
                val seen = history.mapTo(HashSet()) { it.lowercase() }
                _suggestions.value = fromHistory + remote
                    .filter { seen.add(it.lowercase()) }
                    .map { Suggestion(it, fromHistory = false) }
            }
            .onFailure { PlatformLog.w(TAG, "Could not load suggestions", it) }
    }

    fun removeFromHistory(text: String) {
        // Hide it at once; the reload confirms.
        _suggestions.update { list -> list.filterNot { it.fromHistory && it.text == text } }
        viewModelScope.launch {
            attempt { host.history.remove(text) }.onFailure { PlatformLog.w(TAG, "Could not remove a search", it) }
            historyVersion.update { it + 1 }
        }
    }

    fun clearHistory() {
        _suggestions.update { list -> list.filterNot { it.fromHistory } }
        viewModelScope.launch {
            attempt { host.history.clear() }.onFailure { PlatformLog.w(TAG, "Could not clear the search history", it) }
            historyVersion.update { it + 1 }
        }
    }

    // endregion

    // region Channels

    /** Whether the user is subscribed to [item]'s channel; null until known. */
    fun subscribed(item: ChannelInfoItem): StateFlow<Boolean?> = subscriptionStates.getOrPut(item.url) {
        host.subscriptions.observe(item.serviceId, item.url)
            .catch { PlatformLog.w(TAG, "Could not read the subscription", it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_KEEP_MS), null)
    }

    fun toggleSubscription(item: ChannelInfoItem) {
        val subscribed = subscriptionStates[item.url]?.value ?: return
        if (!togglingSubscriptions.add(item.url)) return
        viewModelScope.launch {
            try {
                attempt {
                    if (subscribed) {
                        host.subscriptions.unsubscribe(item.serviceId, item.url)
                    } else {
                        host.subscriptions.subscribe(item)
                    }
                }.onFailure { PlatformLog.w(TAG, "Could not change the subscription", it) }
            } finally {
                togglingSubscriptions.remove(item.url)
            }
        }
    }

    // endregion

    companion object {
        private const val TAG = "SearchViewModel"
        const val ARG_SERVICE_ID = "serviceId"
        const val ARG_QUERY = "query"
        private const val KEY_FILTER = "filter"

        private const val SUGGESTION_DELAY_MS = 150L
        private const val HISTORY_WITH_REMOTE = 3
        private const val HISTORY_ALONE = 25
        private const val SUBSCRIPTION_KEEP_MS = 5_000L

        /** A stable key for a result row (the same URL can be a video and a playlist). */
        fun itemKey(item: InfoItem): String = "${item.infoType}:${item.url}"
    }
}

/** Like [runCatching], but lets cancellation through so stopped work really stops. */
private suspend inline fun <T> attempt(crossinline block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}
