package org.cleanpipe.app.playmode

import android.app.Activity
import android.content.Context
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.app.NewPipeDatabase
import org.cleanpipe.app.R
import org.cleanpipe.app.core.navigation.appNavigator
import org.cleanpipe.app.core.playback.queue.PlayQueue
import org.cleanpipe.app.core.playback.queue.PlaylistPlayQueue
import org.cleanpipe.app.core.playback.queue.SinglePlayQueue
import org.cleanpipe.app.database.playlist.PlaylistMetadataEntry
import org.cleanpipe.app.database.playlist.model.PlaylistEntity
import org.cleanpipe.app.database.playlist.model.PlaylistRemoteEntity
import org.cleanpipe.app.local.bookmark.MergedPlaylistManager
import org.cleanpipe.app.local.history.HistoryRecordManager
import org.cleanpipe.app.local.playlist.LocalPlaylistManager
import org.cleanpipe.app.local.playlist.RemotePlaylistManager
import org.cleanpipe.app.newui.toStreamInfoItem
import org.cleanpipe.app.newui.toVideoItem
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.app.util.ExtractorHelper
import org.cleanpipe.app.util.NavigationHelper
import org.cleanpipe.app.util.play
import org.cleanpipe.library.Library
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.upnext.ListenedSongEntry
import org.cleanpipe.upnext.PlayModePlaylistItem
import org.cleanpipe.upnext.UpNextHost
import org.cleanpipe.upnext.UpNextState

/** Backs the Play Mode tab with local/remote playlists and listened song history. */
class AppUpNextHost(
    context: Context,
    override val videoActions: VideoActions
) : UpNextHost {
    private val app = context.applicationContext
    private val database by lazy { NewPipeDatabase.getInstance(app) }
    private val localPlaylists by lazy { LocalPlaylistManager(database) }
    private val remotePlaylists by lazy { RemotePlaylistManager(database) }
    private val historyManager by lazy { HistoryRecordManager(app) }
    private val prefs by lazy { PreferenceManager.getDefaultSharedPreferences(app) }
    private val stateFlow = MutableStateFlow(UpNextState())
    private val playModeIntroSeenFlow = MutableStateFlow(
        prefs.getBoolean(KEY_PLAY_MODE_INTRO_SEEN, false)
    )
    private val songsIntroSeenFlow = MutableStateFlow(
        prefs.getBoolean(KEY_SONGS_INTRO_SEEN, false)
    )
    private var playlistLoadJob: Job? = null
    private var scope: CoroutineScope? = null

    override val theme: UiTheme
        get() = uiTheme(app)

    /** Grid and Card both mean the grid layout; Auto and List keep the list. */
    override val playlistsGridByDefault: Boolean
        get() {
            val mode = prefs.getString(
                app.getString(R.string.list_view_mode_key),
                app.getString(R.string.list_view_mode_value)
            )
            val grid = app.getString(R.string.list_view_mode_grid_key)
            val card = app.getString(R.string.list_view_mode_card_key)
            return mode == grid || mode == card
        }

    override fun state(): StateFlow<UpNextState> = stateFlow

    override fun start() {
        if (scope != null) return
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = newScope
        val historyEnabled = prefs.getBoolean(app.getString(R.string.enable_watch_history_key), true)
        newScope.launch {
            combine(
                MergedPlaylistManager.getMergedOrderedPlaylists(localPlaylists, remotePlaylists),
                database.playlistStreamDAO().getPlaylistDurations(),
                historyManager.playModeStreamStatistics,
                playModeIntroSeenFlow,
                songsIntroSeenFlow
            ) { rawPlaylists, durations, statistics, playModeIntroSeen, songsIntroSeen ->
                val durationMap = durations.associate { it.playlistId to it.totalDuration }
                val playlists = rawPlaylists.mapNotNull { item ->
                    when (item) {
                        is PlaylistMetadataEntry -> PlayModePlaylistItem(
                            id = item.uid,
                            name = item.orderingName?.takeIf { it.isNotBlank() }
                                ?: app.getString(R.string.play_mode_unnamed_playlist),
                            thumbnailUrl = item.thumbnailUrl,
                            videoCount = item.streamCount,
                            totalDurationSeconds = durationMap[item.uid] ?: 0L,
                            isRemote = false
                        )

                        is PlaylistRemoteEntity -> item.url?.let { url ->
                            PlayModePlaylistItem(
                                id = item.uid,
                                name = item.orderingName?.takeIf { it.isNotBlank() }
                                    ?: app.getString(R.string.play_mode_unnamed_playlist),
                                thumbnailUrl = item.thumbnailUrl,
                                videoCount = item.streamCount ?: -1L,
                                totalDurationSeconds = -1L,
                                isRemote = true,
                                serviceId = item.serviceId,
                                remoteUrl = url,
                                uploader = item.uploader
                            )
                        }

                        else -> null
                    }
                }
                val songs = statistics
                    .sortedByDescending { it.latestAccessDate }
                    .map { entry ->
                        ListenedSongEntry(
                            video = entry.streamEntity.toVideoItem(
                                entry.progressMillis,
                                localId = entry.streamId
                            ),
                            listenedAt = entry.latestAccessDate.toInstant()
                        )
                    }
                UpNextState(
                    playlists = playlists,
                    songs = songs,
                    historyEnabled = historyEnabled,
                    playModeIntroSeen = playModeIntroSeen,
                    songsIntroSeen = songsIntroSeen
                )
            }
                .flowOn(Dispatchers.Default)
                .collect { stateFlow.value = it }
        }
    }

    override fun stop() {
        scope?.cancel()
        scope = null
        playlistLoadJob?.cancel()
        playlistLoadJob = null
    }

    override fun playPlaylist(activity: Activity, playlist: PlayModePlaylistItem) {
        val remoteUrl = if (playlist.isRemote) playlist.remoteUrl ?: return else null
        val targetScope = scope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        playlistLoadJob?.cancel()
        playlistLoadJob = targetScope.launch {
            try {
                val queue: PlayQueue = withContext(Dispatchers.IO) {
                    if (remoteUrl != null) {
                        val info = ExtractorHelper.getPlaylistInfo(playlist.serviceId, remoteUrl, false)
                        PlaylistPlayQueue(info, 0)
                    } else {
                        val entries = localPlaylists.getPlaylistStreams(playlist.id).first()
                        SinglePlayQueue(entries.map { it.toStreamInfoItem() }, 0).apply {
                            name = playlist.name
                        }
                    }
                }
                if (queue.isEmpty) {
                    Toast.makeText(activity, R.string.play_mode_playlist_empty, Toast.LENGTH_SHORT).show()
                } else {
                    queue.play(activity, false)
                    NavigationHelper.openPlayMode(activity)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                Toast.makeText(activity, R.string.play_mode_playlist_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun openPlaylist(activity: Activity, playlist: PlayModePlaylistItem) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        if (playlist.isRemote) {
            val url = playlist.remoteUrl ?: return
            fragmentActivity.appNavigator().openPlaylist(
                fragmentActivity,
                playlist.serviceId,
                url,
                playlist.name
            )
        } else {
            fragmentActivity.appNavigator().showScreen(fragmentActivity, Library.playlistScreen(playlist.id))
        }
    }

    override suspend fun createPlaylist(name: String) {
        withContext(Dispatchers.IO) {
            database.playlistDAO().insert(
                PlaylistEntity(0, name, false, PlaylistEntity.DEFAULT_THUMBNAIL_ID, -1)
            )
        }
    }

    override suspend fun renamePlaylist(playlistId: Long, name: String) {
        localPlaylists.renamePlaylist(playlistId, name)
    }

    override suspend fun deletePlaylist(playlist: PlayModePlaylistItem) {
        if (playlist.isRemote) {
            remotePlaylists.deletePlaylist(playlist.id)
        } else {
            localPlaylists.updatePlaylists(emptyList(), listOf(playlist.id))
        }
    }

    override fun playSong(activity: Activity, song: ListenedSongEntry) {
        NavigationHelper.playInPlayMode(
            activity,
            SinglePlayQueue(song.video.toStreamInfoItem()),
            true
        )
    }

    override suspend fun removeSongFromHistory(entry: ListenedSongEntry) {
        historyManager.deleteStreamHistoryAndState(entry.video.localId)
    }

    override fun openSettings(activity: Activity) {
        NavigationHelper.openSettings(activity)
    }

    override fun markPlayModeIntroSeen() {
        if (playModeIntroSeenFlow.value) return
        playModeIntroSeenFlow.value = true
        prefs.edit().putBoolean(KEY_PLAY_MODE_INTRO_SEEN, true).apply()
    }

    override fun markSongsIntroSeen() {
        if (songsIntroSeenFlow.value) return
        songsIntroSeenFlow.value = true
        prefs.edit().putBoolean(KEY_SONGS_INTRO_SEEN, true).apply()
    }

    companion object {
        private const val KEY_PLAY_MODE_INTRO_SEEN = "play_mode_intro_seen"
        private const val KEY_SONGS_INTRO_SEEN = "play_mode_songs_intro_seen"
    }
}
