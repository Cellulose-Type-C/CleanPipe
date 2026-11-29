package org.cleanpipe.ui.feed

import java.time.Instant
import kotlinx.coroutines.flow.Flow
import org.cleanpipe.ui.VideoItem

/**
 * The newest videos of the channels the user subscribed to, as the app stores them. Home shows
 * them (when the user wants), and so will the Subscriptions tab.
 */
interface SubscriptionFeed {
    /** The stored feed, and again whenever it or its update changes. */
    val state: Flow<FeedState>

    /**
     * Checks the channels for new videos in the background. With [onlyIfStale], nothing happens
     * while the feed is newer than the user's update interval.
     */
    fun refresh(onlyIfStale: Boolean)
}

data class FeedState(
    /** Newest first. */
    val videos: List<VideoItem>,
    /** How many channels the user subscribed to. */
    val channelCount: Int,
    /** When the least recently checked channel was checked; null if one never was. */
    val lastUpdated: Instant?,
    val update: FeedUpdate
)

/** Where the background check for new videos is. */
sealed interface FeedUpdate {
    data object Idle : FeedUpdate

    /** [total] is zero or less while it isn't known yet. */
    data class Running(val done: Int, val total: Int) : FeedUpdate {
        val fraction: Float? get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
    }

    data class Failed(val error: Throwable) : FeedUpdate
}
