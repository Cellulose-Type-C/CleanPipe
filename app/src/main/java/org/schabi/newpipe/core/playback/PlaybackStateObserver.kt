package org.schabi.newpipe.core.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Java views use this to observe the shared playback state only while they are started. */
class PlaybackStateObserver(private val listener: Listener) {
    fun interface Listener {
        fun onState(state: Media3Playback.State)
    }

    private var scope: CoroutineScope? = null

    fun start() {
        if (scope != null) return
        Media3Playback.startObserving()
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = newScope
        newScope.launch {
            Media3Playback.state.collect { listener.onState(it) }
        }
    }

    fun stop() {
        scope?.cancel()
        scope = null
    }
}
