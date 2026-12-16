package org.cleanpipe.ui.playmode

/** What the Play mode screen can ask the app to do. */
interface PlayModeActions {
    fun close()
    fun closeAndStop()
    fun openSettings()
    fun openDetails()
    fun openChannel()
    fun playSuggestion(suggestion: PlayModeSuggestion)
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
    fun toggleLoved()
    fun addCurrentToQueue()
    fun selectQueueItem(index: Int)
    fun removeQueueItem(index: Int)
    fun setPlaybackSpeed(speed: Float)
    fun openOutput()
    fun playAsOverlay()
    fun startSongRadio() {}
    fun startArtistRadio() {}
    fun stopRadio() {}
    fun startSuggestionRadio(suggestion: PlayModeSuggestion) {}
    fun openSongRadioPage() {}
    fun openArtistRadioPage() {}
    fun closeRadioPage() {}
    fun playRadioStation() {}
    fun shuffleRadioStation() {}
    fun playRadioTrack(index: Int) {}
    fun refreshRadioStation() {}
    fun loadMoreRadioTracks() {}
    fun enqueueRadioTrack(track: PlayModeRadioTrack) {}
    fun openTrackRadioPage(track: PlayModeRadioTrack, artistMode: Boolean) {}
    fun openTrackArtist(track: PlayModeRadioTrack) {}
    fun shareRadioTrack(track: PlayModeRadioTrack) {}
    fun saveRadioStationAsPlaylist() {}
    fun openJamSheet() {}
    fun closeJamSheet() {}
    fun startJam(
        serverUrl: String,
        displayName: String,
        guestsCanControl: Boolean,
        password: String = ""
    ) {}
    fun joinJam(
        serverUrl: String,
        roomCodeOrLink: String,
        displayName: String,
        password: String = ""
    ) {}
    fun cancelJamConnect() {}
    fun retryJamReconnect() {}
    fun testJamServer(serverUrl: String) {}
    fun clearJamHealthCheck() {}
    fun kickJamParticipant(participantId: String) {}
    fun reorderQueueItem(fromIndex: Int, toIndex: Int) {}
    fun leaveJam() {}
    fun endJam() {}
    fun setJamGuestsCanControl(allowed: Boolean) {}
    fun shareJamInvite() {}
    fun copyJamCode() {}
}
