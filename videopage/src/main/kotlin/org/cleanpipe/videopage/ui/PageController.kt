package org.cleanpipe.videopage.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.cleanpipe.videopage.VideoRequest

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

    /** Number of attached layers; when there is none, the app has to bring its main screen up. */
    @Volatile
    var attachedLayers = 0

    fun show(request: VideoRequest) {
        _show.value = ShowRequest(request, nextId++)
        _mode.value = PageMode.EXPANDED
    }

    fun settle(mode: PageMode) {
        _mode.value = mode
    }

    /** Fullscreen asked for with the button (landscape counts as fullscreen on its own). */
    val fullscreenRequested = MutableStateFlow(false)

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
