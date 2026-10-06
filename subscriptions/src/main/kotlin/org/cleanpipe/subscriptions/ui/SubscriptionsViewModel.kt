package org.cleanpipe.subscriptions.ui

import android.app.Application
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import org.cleanpipe.subscriptions.Channel
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.feed.FeedState
import org.cleanpipe.ui.feed.FeedUpdate
import org.cleanpipe.ui.onlineFlow

/** What the Subscriptions tab shows. */
internal sealed interface SubscriptionsUiState {
    /** The channels aren't read yet. */
    data object Starting : SubscriptionsUiState

    /** There is nobody to follow yet. */
    data object NoChannels : SubscriptionsUiState

    /** Nothing is stored yet and the first check is under way. */
    data class Loading(val strip: List<StripChannel>, val updating: Updating?) : SubscriptionsUiState

    data class Feed(
        /** The channels in the order of the strip: the ones with new videos first. */
        val strip: List<StripChannel>,
        /** Newest first. */
        val videos: List<VideoItem>,
        /** How many videos the user hasn't seen yet. */
        val newCount: Int,
        val lastUpdated: Instant?,
        /** Set while checking for new videos. */
        val updating: Updating?,
        val notice: Notice?
    ) : SubscriptionsUiState
}

/** A check for new videos under way; [done] and [total] are zero or less while unknown. */
@Immutable
internal data class Updating(val done: Int, val total: Int) {
    val fraction: Float? get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
}

/** One avatar of the strip. */
@Immutable
internal data class StripChannel(val channel: Channel, val hasNew: Boolean)

/** A banner above the feed. */
internal sealed interface Notice {
    /** No connection; the feed shows what was stored at [savedAt]. */
    data class Offline(val savedAt: Instant?) : Notice

    /** The last check for new videos failed. */
    data object UpdateFailed : Notice
}

internal class SubscriptionsViewModel(application: Application) : AndroidViewModel(application) {
    private val host = Subscriptions.host
    private val seenChannels = SeenChannels.of(application)

    /** Whether the last check failed; the feed reports a failure only once, then goes idle. */
    private val updateFailed = MutableStateFlow(false)

    private val channels = host.channels
        .map<List<Channel>, List<Channel>?> { it }
        .onStart { emit(null) }
        .catch { error ->
            Log.e(TAG, "Could not load the channels", error)
            emit(emptyList())
        }

    val state: StateFlow<SubscriptionsUiState> = combine(
        channels,
        host.feed.state.onEach(::noteUpdate),
        onlineFlow(application),
        updateFailed,
        seenChannels.seen,
        ::uiState
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SubscriptionsUiState.Starting)

    /** Checks for new videos when the stored ones are older than the user's update interval. */
    fun refreshIfStale() = host.feed.refresh(onlyIfStale = true)

    /** Pull to refresh, the refresh button and Retry. */
    fun refresh() {
        updateFailed.value = false
        host.feed.refresh(onlyIfStale = false)
    }

    /** Remembers that the user went to [channel], so its videos stop counting as new. */
    fun markSeen(channel: Channel) = seenChannels.markSeen(channel.url)

    private fun noteUpdate(feed: FeedState) {
        when (feed.update) {
            is FeedUpdate.Failed -> updateFailed.value = true
            is FeedUpdate.Running -> updateFailed.value = false
            FeedUpdate.Idle -> Unit
        }
    }

    private fun uiState(
        channels: List<Channel>?,
        feed: FeedState,
        online: Boolean,
        failed: Boolean,
        seen: Map<String, Long>
    ): SubscriptionsUiState {
        if (channels == null) return SubscriptionsUiState.Starting
        if (channels.isEmpty()) return SubscriptionsUiState.NoChannels

        val running = feed.update as? FeedUpdate.Running
        val videos = feed.videos.distinctBy { it.url }
        val newByChannel = newVideos(videos, seen)
        val strip = strip(channels, newByChannel, showNew = running == null)

        // Until the very first check has stored anything, show it loading rather than empty.
        val firstCheckPending = feed.lastUpdated == null && online && !failed
        if (videos.isEmpty() && (running != null || firstCheckPending)) {
            return SubscriptionsUiState.Loading(strip, running?.let { Updating(it.done, it.total) })
        }
        val notice = when {
            !online -> Notice.Offline(feed.lastUpdated)
            failed -> Notice.UpdateFailed
            else -> null
        }
        return SubscriptionsUiState.Feed(
            strip = strip,
            videos = videos,
            newCount = newByChannel.values.sumOf { it.size },
            lastUpdated = feed.lastUpdated,
            updating = running?.let { Updating(it.done, it.total) },
            notice = notice
        )
    }

    /** The videos the user hasn't watched or passed by yet, by the address of their channel. */
    private fun newVideos(videos: List<VideoItem>, seen: Map<String, Long>): Map<String, List<VideoItem>> {
        val oldest = Instant.now().minus(Duration.ofDays(SeenChannels.NEW_WINDOW_DAYS))
        return videos
            .filter { video ->
                val channelUrl = video.channelUrl
                val uploadedAt = video.uploadedAt
                channelUrl != null && uploadedAt != null && video.progress == 0f &&
                    uploadedAt.isAfter(oldest) && uploadedAt.toEpochMilli() > (seen[channelUrl] ?: 0L)
            }
            .groupBy { it.channelUrl.orEmpty() }
    }

    /** The channels with new videos first (the freshest on top), then the rest by name. */
    private fun strip(channels: List<Channel>, newByChannel: Map<String, List<VideoItem>>, showNew: Boolean): List<StripChannel> {
        if (!showNew) return channels.map { StripChannel(it, hasNew = false) }
        val (fresh, others) = channels.partition { it.url in newByChannel }
        val freshest = fresh.sortedByDescending { channel ->
            newByChannel.getValue(channel.url).maxOf { it.uploadedAt ?: Instant.EPOCH }
        }
        return freshest.map { StripChannel(it, hasNew = true) } + others.map { StripChannel(it, hasNew = false) }
    }

    private companion object {
        const val TAG = "SubscriptionsViewModel"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
