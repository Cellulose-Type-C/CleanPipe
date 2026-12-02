package org.cleanpipe.app.playmode

import android.os.Handler
import android.os.Looper
import androidx.annotation.MainThread
import androidx.media3.common.Player
import kotlin.math.max
import org.cleanpipe.app.core.playback.Media3Playback
import org.cleanpipe.app.core.playback.PlaybackStateObserver

/** Keeps the docked now-playing bar in step with the shared Media3 audio session. */
class NowPlayingCardController(private val listener: Listener) {
    /** What the bar should display for one main-thread state of the live session. */
    data class Snapshot(
        @JvmField val visible: Boolean,
        @JvmField val title: String,
        @JvmField val uploader: String,
        @JvmField val thumbnailUrl: String?,
        /** Service and URL of the current item, so late metadata cannot change another item. */
        @JvmField val itemKey: String?,
        /** Media3 [Player.STATE_*], meaningful only while visible. */
        @JvmField val playbackState: Int,
        @JvmField val positionMs: Long,
        @JvmField val durationMs: Long
    ) {
        companion object {
            @JvmField
            val HIDDEN = Snapshot(
                visible = false,
                title = "",
                uploader = "",
                thumbnailUrl = null,
                itemKey = null,
                playbackState = 0,
                positionMs = 0L,
                durationMs = 0L
            )
        }
    }

    /** Told on the main thread whenever the live session or displayed progress changes. */
    fun interface Listener {
        fun onSnapshotChanged(snapshot: Snapshot)
    }

    private val observer = PlaybackStateObserver(::onPlaybackState)
    private val handler = Handler(Looper.getMainLooper())
    private var started = false
    private var lastSnapshot: Snapshot = Snapshot.HIDDEN

    private val progressRefresh = object : Runnable {
        override fun run() {
            if (!started) {
                return
            }
            refresh()
            handler.postDelayed(this, PROGRESS_REFRESH_MS)
        }
    }

    /** Starts observing, or refreshes an observation that is already running. */
    @MainThread
    fun start() {
        if (started) {
            refresh()
            return
        }
        started = true
        observer.start()
        handler.removeCallbacks(progressRefresh)
        handler.postDelayed(progressRefresh, PROGRESS_REFRESH_MS)
    }

    /** Stops observing and reports the bar as hidden. */
    @MainThread
    fun stop() {
        started = false
        handler.removeCallbacks(progressRefresh)
        observer.stop()
        publish(Snapshot.HIDDEN)
    }

    /** Reconciles with the live session, for example after a player-started broadcast. */
    @MainThread
    fun refresh() {
        if (started) {
            onPlaybackState(Media3Playback.state.value)
        }
    }

    private fun onPlaybackState(state: Media3Playback.State) {
        if (!started || !state.audioMode || state.items.isEmpty()) {
            publish(Snapshot.HIDDEN)
            return
        }
        val index = state.index
        if (index < 0 || index >= state.items.size) {
            publish(Snapshot.HIDDEN)
            return
        }
        val item = state.items[index]
        publish(
            Snapshot(
                visible = true,
                title = item.title,
                uploader = item.uploader,
                thumbnailUrl = item.thumbnailUrl,
                itemKey = "${item.serviceId}:${item.url}",
                playbackState = legacyStateOf(state),
                positionMs = max(0L, Media3Playback.currentPosition()),
                durationMs = max(0L, Media3Playback.currentDuration())
            )
        )
    }

    private fun publish(newSnapshot: Snapshot) {
        if (newSnapshot == lastSnapshot) {
            return
        }
        lastSnapshot = newSnapshot
        listener.onSnapshotChanged(newSnapshot)
    }

    companion object {
        private const val PROGRESS_REFRESH_MS = 500L

        private fun legacyStateOf(state: Media3Playback.State): Int {
            return if (state.starting) {
                Player.STATE_BUFFERING
            } else {
                state.playbackState
            }
        }
    }
}
