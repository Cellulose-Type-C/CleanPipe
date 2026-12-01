package org.cleanpipe.desktop.hosts

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.desktop.data.DesktopSettingsStore
import org.cleanpipe.desktop.ui.DesktopNavigator
import org.cleanpipe.desktop.ui.DesktopRoute
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.upnext.ListenedSongEntry
import org.cleanpipe.upnext.PlayModePlaylistItem
import org.cleanpipe.upnext.UpNextHost
import org.cleanpipe.upnext.UpNextState

internal class DesktopUpNextHost(
    private val settings: DesktopSettingsStore,
    private val db: DesktopDatabase,
    override val videoActions: VideoActions,
    private val playMode: DesktopPlayModeController,
    private val navigator: DesktopNavigator
) : UpNextHost {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(UpNextState())
    private var observeJob: Job? = null

    override val theme: UiTheme get() = settings.uiTheme

    override fun state(): StateFlow<UpNextState> = mutableState.asStateFlow()

    override fun start() {
        observeJob?.cancel()
        observeJob = scope.launch {
            combine(
                db.observePlaylists(),
                db.observePlaylistDurations(),
                db.observePlayModeHistory(),
                settings.state
            ) { playlists, durations, history, appSettings ->
                UpNextState(
                    playlists = playlists.map { summary ->
                        val bookmark = summary.bookmark
                        PlayModePlaylistItem(
                            id = summary.id,
                            name = summary.name,
                            thumbnailUrl = summary.thumbnailUrl,
                            videoCount = summary.videoCount,
                            totalDurationSeconds = if (bookmark != null) -1L else (durations[summary.id] ?: 0L),
                            isRemote = bookmark != null,
                            serviceId = bookmark?.serviceId ?: 0,
                            remoteUrl = bookmark?.url,
                            uploader = bookmark?.uploader
                        )
                    },
                    songs = history.map { ListenedSongEntry(it.video, it.watchedAt) },
                    historyEnabled = appSettings.keepWatchHistory,
                    playModeIntroSeen = appSettings.playModeIntroSeen,
                    songsIntroSeen = appSettings.playModeSongsIntroSeen
                )
            }.collect { mutableState.value = it }
        }
    }

    override fun markPlayModeIntroSeen() {
        settings.update { it.copy(playModeIntroSeen = true) }
    }

    override fun markSongsIntroSeen() {
        settings.update { it.copy(playModeSongsIntroSeen = true) }
    }

    override fun stop() {
        observeJob?.cancel()
        observeJob = null
    }

    override fun playPlaylist(activity: PlatformActivity, playlist: PlayModePlaylistItem) {
        if (playlist.isRemote) {
            val url = playlist.remoteUrl ?: return
            navigator.push(DesktopRoute.RemotePlaylist(playlist.serviceId, url, playlist.name))
        } else {
            scope.launch {
                val videos = withContext(Dispatchers.IO) {
                    db.observePlaylistVideos(playlist.id).first()
                }
                if (videos.isNotEmpty()) {
                    playMode.playQueue(videos, 0, playlist.name)
                    navigator.showPlayMode = true
                }
            }
        }
    }

    override fun openPlaylist(activity: PlatformActivity, playlist: PlayModePlaylistItem) {
        if (playlist.isRemote) {
            val url = playlist.remoteUrl ?: return
            navigator.push(DesktopRoute.RemotePlaylist(playlist.serviceId, url, playlist.name))
        } else {
            navigator.push(DesktopRoute.LocalPlaylist(playlistId = playlist.id))
        }
    }

    override suspend fun createPlaylist(name: String) {
        withContext(Dispatchers.IO) { db.createPlaylist(name) }
    }

    override suspend fun renamePlaylist(playlistId: Long, name: String) {
        withContext(Dispatchers.IO) { db.renamePlaylist(playlistId, name) }
    }

    override suspend fun deletePlaylist(playlist: PlayModePlaylistItem) {
        withContext(Dispatchers.IO) {
            if (playlist.isRemote) db.removeRemoteBookmarkById(playlist.id)
            else db.deletePlaylist(playlist.id)
        }
    }

    override fun playSong(activity: PlatformActivity, song: ListenedSongEntry) {
        playMode.playQueue(listOf(song.video), 0, song.video.title)
        navigator.showPlayMode = true
    }

    override suspend fun removeSongFromHistory(entry: ListenedSongEntry) {
        withContext(Dispatchers.IO) { db.removeHistoryEntry(entry.video.localId) }
    }

    override fun openSettings(activity: PlatformActivity) {
        navigator.push(DesktopRoute.Settings)
    }
}
