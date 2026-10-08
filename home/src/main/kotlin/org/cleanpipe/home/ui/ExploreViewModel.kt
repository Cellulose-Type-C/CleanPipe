package org.cleanpipe.home.ui

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.cleanpipe.home.ExplorePage
import org.cleanpipe.home.ExploreChannelGroup
import org.cleanpipe.home.ExploreKiosk
import org.cleanpipe.home.ExploreKioskKind
import org.cleanpipe.home.Home
import org.cleanpipe.ui.VideoItem

/** Whether a list has more videos after the ones shown, and what getting them last did. */
internal enum class More { NONE, AVAILABLE, LOADING, FAILED }

/** What the chosen list shows. */
internal sealed interface ExploreList {
    data object Loading : ExploreList

    @Immutable
    data class Loaded(val videos: List<VideoItem>, val more: More) : ExploreList

    @Immutable
    data class Channels(val groups: List<ExploreChannelGroup>) : ExploreList

    data object Failed : ExploreList
}

@Immutable
internal data class ExploreState(
    val kiosks: List<ExploreKiosk>,
    val selected: String?,
    val list: ExploreList
)

internal class ExploreViewModel(private val savedState: SavedStateHandle) : ViewModel() {
    private val source = Home.host.explore
    private val kiosks = runCatching { source.kiosks }.getOrDefault(emptyList())

    private val selected = savedState.getStateFlow(KEY_SELECTED, kiosks.firstOrNull()?.id)

    /** Every list loaded so far, so switching back to one is instant. */
    private val lists = MutableStateFlow<Map<String, ExploreList>>(emptyMap())

    val state: StateFlow<ExploreState> = combine(selected, lists) { id, lists ->
        ExploreState(kiosks, id, lists[id] ?: ExploreList.Loading)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        ExploreState(kiosks, selected.value, ExploreList.Loading)
    )

    init {
        selected.value?.let(::load)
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
                    moreOf(page)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not load more of $id", e)
                shown.copy(more = More.FAILED)
            }
            lists.update { it + (id to result) }
        }
    }

    private fun load(id: String) {
        lists.update { it + (id to ExploreList.Loading) }
        viewModelScope.launch {
            val result = try {
                if (kiosks.firstOrNull { it.id == id }?.kind == ExploreKioskKind.CHANNELS) {
                    ExploreList.Channels(source.loadChannels(id))
                } else {
                    source.load(id).let { ExploreList.Loaded(it.videos, moreOf(it)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not load $id", e)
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
