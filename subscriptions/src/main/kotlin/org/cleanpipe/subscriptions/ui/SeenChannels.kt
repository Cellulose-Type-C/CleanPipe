package org.cleanpipe.subscriptions.ui

import android.content.Context
import androidx.core.content.edit
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * When the user last opened each channel from the strip. A channel only counts as having new
 * videos for what it uploaded after that (and not longer ago than [NEW_WINDOW_DAYS]).
 */
internal class SeenChannels private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val _seen = MutableStateFlow(prefs.all.mapNotNull { (url, at) -> (at as? Long)?.let { url to it } }.toMap())

    /** Channel address to the moment (epoch milliseconds) it was last opened. */
    val seen: StateFlow<Map<String, Long>> = _seen.asStateFlow()

    fun markSeen(channelUrl: String, at: Instant = Instant.now()) {
        prefs.edit { putLong(channelUrl, at.toEpochMilli()) }
        _seen.value = _seen.value + (channelUrl to at.toEpochMilli())
    }

    companion object {
        private const val FILE = "cleanpipe_subscriptions_seen"

        /** Uploads older than this are never called new. */
        const val NEW_WINDOW_DAYS = 3L

        @Volatile
        private var instance: SeenChannels? = null

        fun of(context: Context): SeenChannels = instance ?: synchronized(this) {
            instance ?: SeenChannels(context.applicationContext).also { instance = it }
        }
    }
}
