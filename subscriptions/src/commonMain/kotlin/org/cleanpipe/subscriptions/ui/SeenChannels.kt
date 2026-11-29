package org.cleanpipe.subscriptions.ui

import java.time.Instant
import kotlinx.coroutines.flow.StateFlow
import org.cleanpipe.ui.platform.PlatformContext

/**
 * When the user last opened each channel from the strip. A channel only counts as having new
 * videos for what it uploaded after that (and not longer ago than [NEW_WINDOW_DAYS]).
 */
internal expect class SeenChannels {
    /** Channel address to the moment (epoch milliseconds) it was last opened. */
    val seen: StateFlow<Map<String, Long>>

    fun markSeen(channelUrl: String, at: Instant = Instant.now())

    companion object {
        val NEW_WINDOW_DAYS: Long
        fun of(context: PlatformContext): SeenChannels
    }
}
