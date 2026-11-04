package org.cleanpipe.ui.playmode

/** What the Play mode screen can ask the app to do. */
interface PlayModeActions {
    fun close()
    fun closeAndStop()
    fun openSettings()
    fun openDetails()
    fun loadPlaylists(forSaving: Boolean)
    fun openPlaylist(playlist: PlayModePlaylist)
    fun saveToPlaylist(playlist: PlayModePlaylist)
    fun createPlaylist(name: String)
    fun loadLyrics()
    fun playPause()
    fun previous()
    fun next()
    fun seekTo(positionMs: Long)
    fun toggleShuffle()
    fun cycleRepeat()
    fun share()
    fun selectQueueItem(index: Int)
    fun removeQueueItem(index: Int)
    fun setPlaybackSpeed(speed: Float)
    fun openOutput()
    fun playAsOverlay()
}
