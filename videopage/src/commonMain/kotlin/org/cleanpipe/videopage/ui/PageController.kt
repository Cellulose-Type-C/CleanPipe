package org.cleanpipe.videopage.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.VideoRequest
import org.cleanpipe.videopage.playback.PlaybackEngine

/** Where the page layer is resting. */
internal enum class PageMode { HIDDEN, MINI, EXPANDED }

/** A request to show, numbered so asking for the same video twice still expands the page. */
internal data class ShowRequest(val request: VideoRequest, val id: Long)

/**
 * Process-wide state of the page layer. It outlives the activity, so the page comes back the way
 * it was after a rotation or when the app returns from the background.
 */
internal object PageController {
    private var nextId = 0L

    private val _show = MutableStateFlow<ShowRequest?>(null)
    val show: StateFlow<ShowRequest?> = _show.asStateFlow()

    private val _mode = MutableStateFlow(PageMode.HIDDEN)
    val mode: StateFlow<PageMode> = _mode.asStateFlow()

    /** Number of started page layers. A stopped main screen cannot show a newly opened video. */
    @Volatile
    var startedLayers = 0

    fun show(request: VideoRequest) {
        _show.value = ShowRequest(request, nextId++)
        _mode.value = PageMode.EXPANDED
    }

    /**
     * Rests the page in [mode]. The mini player only stands for a video that plays in the page:
     * while another player of the app has the sound (Play mode, which has a page of its own, or
     * the popup) and the page plays nothing, minimizing closes the page instead.
     */
    fun settle(mode: PageMode) {
        if (mode == PageMode.MINI && VideoPage.host.isBackgroundPlaybackActive()) {
            close()
            return
        }
        _mode.value = mode
    }

    /** What the attached layers do when the page closes, such as forgetting the shown video. */
    private val closeListeners = mutableListOf<() -> Unit>()

    fun addCloseListener(listener: () -> Unit) {
        closeListeners += listener
    }

    fun removeCloseListener(listener: () -> Unit) {
        closeListeners -= listener
    }

    /** Hides the page until the next [show]. It does not stop playback, see [VideoPage.close]. */
    fun close() {
        fullscreenRequested.value = false
        // A fullscreen handoff from the popup that never reaches a live layer must not linger and
        // force an unrelated video fullscreen the next time a layer starts.
        pendingFullscreenFromPopup = false
        closeListeners.toList().forEach { it() }
        _mode.value = PageMode.HIDDEN
    }

    /** Fullscreen asked for with the button (landscape counts as fullscreen on its own). */
    val fullscreenRequested = MutableStateFlow(false)

    /** Set when expanding from the floating popup so the video page opens directly in fullscreen. */
    @Volatile
    var pendingFullscreenFromPopup = false

    private val expandFullscreenListeners = mutableListOf<() -> Unit>()

    fun addExpandFullscreenListener(listener: () -> Unit) {
        expandFullscreenListeners += listener
    }

    fun removeExpandFullscreenListener(listener: () -> Unit) {
        expandFullscreenListeners -= listener
    }

    fun requestFullscreenFromPopup() {
        pendingFullscreenFromPopup = true
        fullscreenRequested.value = true
        if (startedLayers > 0) {
            expandFullscreenListeners.toList().forEach { it() }
        }
    }

    /** While in Android PiP only the video surface is drawn; controls are hidden. */
    val pictureInPicture = MutableStateFlow(false)

    /** Back actions of the page; the enabled one with the highest priority wins. */
    private val backHandlers = mutableListOf<BackEntry>()

    class BackEntry(val priority: Int, var enabled: Boolean, var action: () -> Unit)

    fun addBackHandler(entry: BackEntry) {
        backHandlers += entry
    }

    fun removeBackHandler(entry: BackEntry) {
        backHandlers -= entry
    }

    fun handleBack(): Boolean {
        val entry = backHandlers.filter { it.enabled }.maxByOrNull { it.priority } ?: return false
        entry.action()
        return true
    }
}

/** Back priorities, highest first served. */
internal object BackPriority {
    const val SHEET = 30
    const val FULLSCREEN = 20
    const val MINIMIZE = 10
}
