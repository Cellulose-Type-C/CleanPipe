package org.cleanpipe.app.librarypage

import android.app.Activity
import android.content.Context
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.reactive.asFlow
import kotlinx.coroutines.rx3.await
import kotlinx.coroutines.rx3.awaitSingle
import kotlinx.coroutines.rx3.awaitSingleOrNull
import kotlinx.coroutines.withContext
import org.cleanpipe.app.NewPipeDatabase
import org.cleanpipe.app.R
import org.cleanpipe.app.core.navigation.appNavigator
import org.cleanpipe.app.database.playlist.PlaylistMetadataEntry
import org.cleanpipe.app.database.playlist.PlaylistStreamEntry
import org.cleanpipe.app.database.playlist.model.PlaylistEntity
import org.cleanpipe.app.database.playlist.model.PlaylistRemoteEntity
import org.cleanpipe.app.local.bookmark.MergedPlaylistManager
import org.cleanpipe.app.local.history.HistoryRecordManager
import org.cleanpipe.app.local.playlist.LocalPlaylistManager
import org.cleanpipe.app.local.playlist.PlayListShareMode
import org.cleanpipe.app.local.playlist.RemotePlaylistManager
import org.cleanpipe.app.local.playlist.export
import org.cleanpipe.app.loved.LovedVideosStore
import org.cleanpipe.app.newui.toVideoItem
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.app.newui.watchedFraction
import org.cleanpipe.extractor.ServiceList
import org.cleanpipe.library.Bookmark
import org.cleanpipe.library.HistoryEntry
import org.cleanpipe.library.LibraryHost
import org.cleanpipe.library.LovedVideos
import org.cleanpipe.library.PlaylistSummary
import org.cleanpipe.library.Playlists
import org.cleanpipe.library.WatchHistory
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.theme.UiTheme

/**
 * Plugs the app's history, playlists and screens into the new Library. This is the only place
 * where the Library and the old code meet.
 */
class AppLibraryHost(context: Context, override val videoActions: VideoActions) : LibraryHost {
    private val app = context.applicationContext

    override val theme: UiTheme
        get() = uiTheme(app)

    override val history: WatchHistory = History(app)
    override val playlists: Playlists = LocalPlaylists(app)
    override val loved: LovedVideos = LovedVideosStore.get(app)

    override fun showScreen(activity: Activity, screen: Fragment) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        fragmentActivity.appNavigator().showScreen(fragmentActivity, screen)
    }

    override fun openSearch(activity: Activity) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        fragmentActivity.appNavigator().openSearch(fragmentActivity, ServiceList.YouTube.serviceId)
    }

    override fun openDownloads(activity: Activity) {
        activity.startActivity(android.content.Intent(activity, org.cleanpipe.app.download.DownloadActivity::class.java))
    }

    override fun openSettings(activity: Activity) {
        activity.startActivity(android.content.Intent(activity, org.cleanpipe.app.settings.SettingsActivity::class.java))
    }

    override fun openAbout(activity: Activity) {
        org.cleanpipe.app.util.NavigationHelper.openAbout(activity)
    }

    override fun openRemotePlaylist(activity: Activity, serviceId: Int, url: String, name: String) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        fragmentActivity.appNavigator().openPlaylist(fragmentActivity, serviceId, url, name)
    }

    private class History(private val context: Context) : WatchHistory {
        private val manager by lazy { HistoryRecordManager(context) }
        private val prefs = PreferenceManager.getDefaultSharedPreferences(context)

        override val isEnabled: Boolean
            get() = prefs.getBoolean(context.getString(R.string.enable_watch_history_key), true)

        override fun entries(): Flow<List<HistoryEntry>> = manager.streamStatistics.asFlow()
            .map { statistics ->
                statistics
                    .sortedByDescending { it.latestAccessDate }
                    .map { entry ->
                        HistoryEntry(
                            video = entry.streamEntity.toVideoItem(entry.progressMillis, localId = entry.streamId),
                            watchedAt = entry.latestAccessDate.toInstant()
                        )
                    }
            }
            .flowOn(Dispatchers.Default)

        override suspend fun remove(entry: HistoryEntry) {
            manager.deleteStreamHistoryAndState(entry.video.localId).await()
        }

        override suspend fun clear() {
            manager.deleteWholeStreamHistory().await()
            manager.deleteCompleteStreamStateHistory().await()
        }
    }

    private class LocalPlaylists(private val context: Context) : Playlists {
        private val database by lazy { NewPipeDatabase.getInstance(context) }
        private val local by lazy { LocalPlaylistManager(database) }
        private val remote by lazy { RemotePlaylistManager(database) }
        private val watchLaterName: String get() = context.getString(R.string.watch_later)
        private val lovedName: String get() = context.getString(org.cleanpipe.library.R.string.lb_loved_videos)

        override fun all(): Flow<List<PlaylistSummary>> = MergedPlaylistManager.getMergedOrderedPlaylists(local, remote)
            .asFlow()
            .map { playlists ->
                playlists.mapNotNull { playlist ->
                    when (playlist) {
                        is PlaylistMetadataEntry ->
                            playlist
                                .takeIf { it.orderingName != watchLaterName && it.orderingName != lovedName }
                                ?.toSummary()

                        is PlaylistRemoteEntity -> PlaylistSummary(
                            id = playlist.uid,
                            name = playlist.orderingName.orEmpty(),
                            thumbnailUrl = playlist.thumbnailUrl,
                            videoCount = playlist.streamCount ?: -1,
                            bookmark = playlist.url?.let { Bookmark(playlist.serviceId, it, playlist.uploader) }
                        )

                        else -> null
                    }
                }
            }

        override suspend fun watchLaterId(): Long = local.getOrCreatePlaylist(watchLaterName).awaitSingle()

        override fun summary(playlistId: Long): Flow<PlaylistSummary?> = local.playlists.asFlow()
            .map { playlists -> playlists.firstOrNull { it.uid == playlistId }?.toSummary() }

        override fun videos(playlistId: Long): Flow<List<VideoItem>> = local.getPlaylistStreams(playlistId).asFlow()
            .map { entries -> entries.map { it.toVideoItem() } }
            .flowOn(Dispatchers.Default)

        override suspend fun create(name: String): Long = withContext(Dispatchers.IO) {
            // Newest first: a negative index puts it above the user's ordered playlists.
            database.playlistDAO().insert(PlaylistEntity(0, name, false, PlaylistEntity.DEFAULT_THUMBNAIL_ID, -1))
        }

        override suspend fun rename(playlistId: Long, name: String) {
            local.renamePlaylist(playlistId, name).awaitSingleOrNull()
        }

        override suspend fun delete(playlistId: Long) {
            local.updatePlaylists(emptyList(), listOf(playlistId)).await()
        }

        override suspend fun remove(playlistId: Long, video: VideoItem) {
            // Match by url: the row position captured when the menu opened goes stale if the
            // playlist shifts in the meantime, and would remove the wrong video.
            keepOnly(playlistId) { it.streamEntity.url != video.url }
        }

        override suspend fun removeWatched(playlistId: Long): Int {
            var removed = 0
            keepOnly(playlistId) { entry ->
                val watched = watchedFraction(entry.progressMillis, entry.streamEntity.duration) >= VideoItem.WATCHED_FRACTION
                if (watched) removed++
                !watched
            }
            return removed
        }

        override suspend fun removeAll(playlistId: Long) {
            keepOnly(playlistId) { false }
        }

        override suspend fun setCover(playlistId: Long, video: VideoItem) {
            // Match by url, for the same staleness reason as remove().
            val entry = entries(playlistId).firstOrNull { it.streamEntity.url == video.url } ?: return
            local.changePlaylistThumbnail(playlistId, entry.streamId, true).awaitSingleOrNull()
        }

        override suspend fun shareLink(playlistId: Long): String = withContext(Dispatchers.Default) {
            export(PlayListShareMode.YOUTUBE_TEMP_PLAYLIST, entries(playlistId), context)
        }

        override suspend fun removeBookmark(bookmarkId: Long) {
            remote.deletePlaylist(bookmarkId).await()
        }

        private suspend fun entries(playlistId: Long): List<PlaylistStreamEntry> = local.getPlaylistStreams(playlistId).firstOrError().await()

        /** Rewrites the playlist with the entries that pass [keep], fixing its cover if needed. */
        private suspend fun keepOnly(playlistId: Long, keep: (PlaylistStreamEntry) -> Boolean) {
            val kept = entries(playlistId).filter(keep).map { it.streamId }
            local.updateJoin(playlistId, kept).await()
            withContext(Dispatchers.IO) {
                // A cover the user didn't pick follows the playlist's videos, and so does a picked
                // one whose video just left.
                val picked = local.getIsPlaylistThumbnailPermanent(playlistId) &&
                    local.getPlaylistThumbnailStreamId(playlistId) in kept
                if (!picked) {
                    val cover = local.getAutomaticPlaylistThumbnailStreamId(playlistId)
                    local.changePlaylistThumbnail(playlistId, cover, false).blockingGet()
                }
            }
        }

        private fun PlaylistMetadataEntry.toSummary() = PlaylistSummary(
            id = uid,
            name = orderingName.orEmpty(),
            thumbnailUrl = thumbnailUrl,
            videoCount = streamCount
        )

        private fun PlaylistStreamEntry.toVideoItem(): VideoItem = streamEntity.toVideoItem(progressMillis, localId = joinIndex.toLong())
    }
}
