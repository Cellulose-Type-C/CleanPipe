package org.cleanpipe.home.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.cleanpipe.home.ExploreChannelGroup
import org.cleanpipe.home.ExploreKiosk
import org.cleanpipe.home.ExploreKioskKind
import org.cleanpipe.home.ExplorePage
import org.cleanpipe.home.Home
import org.cleanpipe.ui.CountryLocationState
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.platform.PlatformLog

/** Whether a list has more videos after the ones shown, and what getting them last did. */
internal enum class More { NONE, AVAILABLE, LOADING, FAILED }

/** What the chosen list shows. */
internal sealed interface ExploreList {
    data object Loading : ExploreList

    @Immutable
    data class Loaded(
        val videos: List<VideoItem>,
        val more: More,
        val filteredOutCount: Int = 0
    ) : ExploreList

    @Immutable
    data class Channels(
        val groups: List<ExploreChannelGroup>,
        val filteredOutCount: Int = 0
    ) : ExploreList

    data object Failed : ExploreList
}

@Immutable
internal data class ExploreState(
    val kiosks: List<ExploreKiosk>,
    val selected: String?,
    val list: ExploreList,
    val country: CountryLocationState = CountryLocationState.DEFAULT
)

internal class ExploreViewModel(private val savedState: SavedStateHandle) : ViewModel() {
    private val host get() = Home.host
    private val source = host.explore
    private val kiosks = runCatching { source.kiosks }.getOrDefault(emptyList())

    private val selected = savedState.getStateFlow(KEY_SELECTED, kiosks.firstOrNull()?.id)

    /** Every list loaded so far, so switching back to one is instant. */
    private val lists = MutableStateFlow<Map<String, ExploreList>>(emptyMap())
    private var loadJob: Job? = null

    val state: StateFlow<ExploreState> = combine(selected, lists, host.country.countryState) { id, lists, country ->
        ExploreState(kiosks, id, lists[id] ?: ExploreList.Loading, country)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        ExploreState(kiosks, selected.value, ExploreList.Loading, host.country.countryState.value)
    )

    init {
        selected.value?.let(::load)
        viewModelScope.launch {
            host.country.countryState
                .map { listOf(it.enabled, it.effectiveCode, it.mode.prefValue, it.matchLanguage, it.anonymousSearch) }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    loadJob?.cancel()
                    source.clearPagination()
                    lists.value = emptyMap()
                    selected.value?.let(::load)
                }
        }
    }

    fun select(id: String) {
        savedState[KEY_SELECTED] = id
        if (lists.value[id].let { it !is ExploreList.Loaded && it !is ExploreList.Channels }) load(id)
    }

    fun retry() {
        selected.value?.let(::load)
    }

    /** Gets the page which follows the videos shown, once for each request of the footer. */
    fun loadMore() {
        val id = selected.value ?: return
        val shown = lists.value[id] as? ExploreList.Loaded ?: return
        if (shown.more != More.AVAILABLE && shown.more != More.FAILED) return

        lists.update { it + (id to shown.copy(more = More.LOADING)) }
        viewModelScope.launch {
            val result = try {
                val page = source.loadMore(id)
                ExploreList.Loaded(
                    // A video which comes again on a later page would be two items with one key
                    (shown.videos + page.videos).distinctBy { it.url },
                    moreOf(page),
                    shown.filteredOutCount + page.filteredOutCount
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlatformLog.w(TAG, "Could not load more of $id", e)
                shown.copy(more = More.FAILED)
            }
            lists.update { it + (id to result) }
        }
    }

    private fun load(id: String) {
        loadJob?.cancel()
        lists.update { it + (id to ExploreList.Loading) }
        loadJob = viewModelScope.launch {
            val result = try {
                if (kiosks.firstOrNull { it.id == id }?.kind == ExploreKioskKind.CHANNELS) {
                    source.loadChannelsPage(id).let { ExploreList.Channels(it.groups, it.filteredOutCount) }
                } else {
                    source.load(id).let { ExploreList.Loaded(it.videos, moreOf(it), it.filteredOutCount) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlatformLog.w(TAG, "Could not load $id", e)
                ExploreList.Failed
            }
            lists.update { it + (id to result) }
        }
    }

    private fun moreOf(page: ExplorePage): More = if (page.hasMore) More.AVAILABLE else More.NONE

    private companion object {
        const val TAG = "ExploreViewModel"
        const val KEY_SELECTED = "selected"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
