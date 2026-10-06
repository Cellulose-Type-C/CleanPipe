package org.cleanpipe.home.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.cleanpipe.home.Home
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.feed.FeedState
import org.cleanpipe.ui.feed.FeedUpdate
import org.cleanpipe.ui.onlineFlow

/** What Home shows. */
internal sealed interface HomeUiState {
    /** The setting isn't read yet. */
    data object Starting : HomeUiState

    /** The user keeps Home clean: the feed isn't wanted here. */
    data object FeedOff : HomeUiState

    /** The feed is wanted, but there is no channel to follow yet. */
    data object NoChannels : HomeUiState

    /** Nothing is stored yet and the first check is under way. */
    data class Loading(val progress: Float?) : HomeUiState

    data class Feed(
        val videos: List<VideoItem>,
        /** Set while checking for new videos. */
        val updating: Updating?,
        val notice: Notice?
    ) : HomeUiState
}

/** A check for new videos under way; [fraction] is null while its size isn't known. */
internal data class Updating(val fraction: Float?)

/** A banner above the feed. */
internal sealed interface Notice {
    /** No connection; the feed shows what was stored at [savedAt]. */
    data class Offline(val savedAt: Instant?) : Notice

    /** The last check for new videos failed. */
    data object UpdateFailed : Notice
}

internal class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val host = Home.host

    /** Whether the last check failed; the feed reports a failure only once, then goes idle. */
    private val updateFailed = MutableStateFlow(false)

    private val feedOnHome = host.feedOnHome()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<HomeUiState> = feedOnHome
        .flatMapLatest { on ->
            when (on) {
                null -> flowOf(HomeUiState.Starting)
                false -> flowOf(HomeUiState.FeedOff)
                true -> combine(
                    host.feed.state.onEach(::noteUpdate),
                    onlineFlow(application),
                    updateFailed,
                    ::feedState
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState.Starting)

    /** Checks for new videos when the stored ones are older than the user's update interval. */
    fun refreshIfStale() {
        // On the first visit the setting may not be read yet; wait for it.
        viewModelScope.launch {
            if (feedOnHome.filterNotNull().first()) host.feed.refresh(onlyIfStale = true)
        }
    }

    /** Pull to refresh, and Retry. */
    fun refresh() {
        updateFailed.value = false
        host.feed.refresh(onlyIfStale = false)
    }

    fun setFeedOnHome(enabled: Boolean) {
        host.setFeedOnHome(enabled)
        if (enabled) host.feed.refresh(onlyIfStale = true)
    }

    private fun noteUpdate(feed: FeedState) {
        when (feed.update) {
            is FeedUpdate.Failed -> updateFailed.value = true
            is FeedUpdate.Running -> updateFailed.value = false
            FeedUpdate.Idle -> Unit
        }
    }

    private fun feedState(feed: FeedState, online: Boolean, failed: Boolean): HomeUiState {
        if (feed.channelCount == 0) return HomeUiState.NoChannels
        val running = feed.update as? FeedUpdate.Running
        val videos = feed.videos.distinctBy { it.url }
        // Until the very first check has stored anything, show it loading rather than empty.
        val firstCheckPending = feed.lastUpdated == null && online && !failed
        if (videos.isEmpty() && (running != null || firstCheckPending)) {
            return HomeUiState.Loading(running?.fraction)
        }
        val notice = when {
            !online -> Notice.Offline(feed.lastUpdated)
            failed -> Notice.UpdateFailed
            else -> null
        }
        return HomeUiState.Feed(videos, running?.let { Updating(it.fraction) }, notice)
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
