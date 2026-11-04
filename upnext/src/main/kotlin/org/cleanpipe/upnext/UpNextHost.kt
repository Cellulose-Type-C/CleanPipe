package org.cleanpipe.upnext

import android.app.Activity
import kotlinx.coroutines.flow.StateFlow
import org.cleanpipe.ui.theme.UiTheme

/**
 * What the app gives the Up next tab: the live queue of its music player and the actions on it.
 *
 * [start] and [stop] come from the screen's onStart and onStop, so the app only holds on to the
 * player while the page is visible.
 */
interface UpNextHost {
    val theme: UiTheme

    /** The current queue, updated while the page is shown. */
    fun state(): StateFlow<UpNextState>

    /** Starts following the player. Called when the page becomes visible. */
    fun start()

    /** Stops following the player. Called when the page goes away. */
    fun stop()

    /** Jumps to the queue item at [index]. */
    fun select(activity: Activity, index: Int)

    /** Removes the queue item at [index]. */
    fun remove(activity: Activity, index: Int)

    fun toggleShuffle()

    fun cycleRepeat()

    /** Opens the full Play mode screen for the playing track. */
    fun openPlayMode(activity: Activity)
}
