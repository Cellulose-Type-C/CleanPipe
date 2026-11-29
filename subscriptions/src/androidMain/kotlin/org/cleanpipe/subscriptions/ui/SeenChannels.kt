package org.cleanpipe.subscriptions.ui

import android.content.Context
import androidx.core.content.edit
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.cleanpipe.ui.platform.PlatformContext

internal actual class SeenChannels private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val _seen = MutableStateFlow(prefs.all.mapNotNull { (url, at) -> (at as? Long)?.let { url to it } }.toMap())

    actual val seen: StateFlow<Map<String, Long>> = _seen.asStateFlow()

    actual fun markSeen(channelUrl: String, at: Instant) {
        prefs.edit { putLong(channelUrl, at.toEpochMilli()) }
        _seen.value = _seen.value + (channelUrl to at.toEpochMilli())
    }

    actual companion object {
        private const val FILE = "cleanpipe_subscriptions_seen"
        actual const val NEW_WINDOW_DAYS = 3L

        @Volatile
        private var instance: SeenChannels? = null

        actual fun of(context: PlatformContext): SeenChannels = instance ?: synchronized(this) {
            instance ?: SeenChannels(context.applicationContext).also { instance = it }
        }
    }
}
