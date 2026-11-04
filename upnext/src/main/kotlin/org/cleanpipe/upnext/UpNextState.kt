package org.cleanpipe.upnext

import org.cleanpipe.ui.playmode.PlayModeQueueItem
import org.cleanpipe.ui.playmode.PlayModeRepeat

/**
 * The Up next page's state: the queue of the playing music, with the current track's [index].
 * When nothing plays, [hasPlayer] is false and [queue] is empty.
 */
data class UpNextState(
    val hasPlayer: Boolean = false,
    val playing: Boolean = false,
    val queue: List<PlayModeQueueItem> = emptyList(),
    val index: Int = 0,
    val shuffled: Boolean = false,
    val repeat: PlayModeRepeat = PlayModeRepeat.OFF
)
