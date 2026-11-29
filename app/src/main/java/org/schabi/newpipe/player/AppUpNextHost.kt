package org.schabi.newpipe.player

import android.app.Activity
import android.content.Context
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.disposables.SerialDisposable
import io.reactivex.rxjava3.schedulers.Schedulers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.reactive.asFlow
import kotlinx.coroutines.rx3.await
import kotlinx.coroutines.rx3.awaitSingleOrNull
import kotlinx.coroutines.withContext
import org.cleanpipe.library.Library
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.upnext.ListenedSongEntry
import org.cleanpipe.upnext.PlayModePlaylistItem
import org.cleanpipe.upnext.UpNextHost
import org.cleanpipe.upnext.UpNextState
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.database.playlist.PlaylistMetadataEntry
import org.schabi.newpipe.database.playlist.model.PlaylistEntity
import org.schabi.newpipe.database.playlist.model.PlaylistRemoteEntity
import org.schabi.newpipe.local.bookmark.MergedPlaylistManager
import org.schabi.newpipe.local.history.HistoryRecordManager
import org.schabi.newpipe.local.playlist.LocalPlaylistManager
import org.schabi.newpipe.local.playlist.RemotePlaylistManager
import org.schabi.newpipe.newui.toStreamInfoItem
import org.schabi.newpipe.newui.toVideoItem
import org.schabi.newpipe.newui.uiTheme
import org.schabi.newpipe.player.playqueue.PlayQueue
import org.schabi.newpipe.player.playqueue.PlaylistPlayQueue
import org.schabi.newpipe.player.playqueue.SinglePlayQueue
import org.schabi.newpipe.util.ExtractorHelper
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.util.PlayModeHelper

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
    private val playlistLoad = SerialDisposable()
    private var scope: CoroutineScope? = null

    override val theme: UiTheme
        get() = uiTheme(app)

    override fun state(): StateFlow<UpNextState> = stateFlow

    override fun start() {
        if (scope != null) return
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = newScope
        val historyEnabled = prefs.getBoolean(app.getString(R.string.enable_watch_history_key), true)
        newScope.launch {
            combine(
                MergedPlaylistManager.getMergedOrderedPlaylists(localPlaylists, remotePlaylists).asFlow(),
                database.playlistStreamDAO().getPlaylistDurations().asFlow(),
                historyManager.playModeStreamStatistics.asFlow()
            ) { rawPlaylists, durations, statistics ->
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
                    historyEnabled = historyEnabled
                )
            }
                .flowOn(Dispatchers.Default)
                .collect { stateFlow.value = it }
        }
    }

    override fun stop() {
        scope?.cancel()
        scope = null
        playlistLoad.set(null)
    }

    override fun playPlaylist(activity: Activity, playlist: PlayModePlaylistItem) {
        val queueRequest = if (playlist.isRemote) {
            val url = playlist.remoteUrl ?: return
            ExtractorHelper.getPlaylistInfo(playlist.serviceId, url, false)
                .subscribeOn(Schedulers.io())
                .map { info -> PlaylistPlayQueue(info, 0) as PlayQueue }
        } else {
            localPlaylists.getPlaylistStreams(playlist.id)
                .firstOrError()
                .map { entries ->
                    SinglePlayQueue(entries.map { it.toStreamInfoItem() }, 0).apply {
                        name = playlist.name
                    } as PlayQueue
                }
        }
        playlistLoad.set(
            queueRequest
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ queue ->
                    if (queue.isEmpty) {
                        Toast.makeText(activity, R.string.play_mode_playlist_empty, Toast.LENGTH_SHORT).show()
                    } else {
                        PlayModeHelper.play(activity, queue, false)
                        NavigationHelper.openPlayMode(activity)
                    }
                }, {
                    Toast.makeText(activity, R.string.play_mode_playlist_failed, Toast.LENGTH_SHORT).show()
                })
        )
    }

    override fun openPlaylist(activity: Activity, playlist: PlayModePlaylistItem) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        if (playlist.isRemote) {
            val url = playlist.remoteUrl ?: return
            NavigationHelper.openPlaylistFragment(
                fragmentActivity.supportFragmentManager,
                playlist.serviceId,
                url,
                playlist.name
            )
        } else {
            NavigationHelper.showScreen(
                fragmentActivity.supportFragmentManager,
                Library.playlistScreen(playlist.id)
            )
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
        localPlaylists.renamePlaylist(playlistId, name).awaitSingleOrNull()
    }

    override suspend fun deletePlaylist(playlist: PlayModePlaylistItem) {
        if (playlist.isRemote) {
            remotePlaylists.deletePlaylist(playlist.id).await()
        } else {
            localPlaylists.updatePlaylists(emptyList(), listOf(playlist.id)).await()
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
        historyManager.deleteStreamHistoryAndState(entry.video.localId).await()
    }

    override fun openSettings(activity: Activity) {
        NavigationHelper.openSettings(activity)
    }
}
