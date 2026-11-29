package org.cleanpipe.desktop.hosts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.desktop.data.DesktopSettingsStore
import org.cleanpipe.desktop.ui.DesktopNavigator
import org.cleanpipe.desktop.ui.DesktopRoute
import org.cleanpipe.library.HistoryEntry
import org.cleanpipe.library.LibraryHost
import org.cleanpipe.library.LovedVideos
import org.cleanpipe.library.PlaylistSummary
import org.cleanpipe.library.Playlists
import org.cleanpipe.library.WatchHistory
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.theme.UiTheme
import org.schabi.newpipe.extractor.ServiceList

internal class DesktopLibraryHost(
    private val settings: DesktopSettingsStore,
    private val db: DesktopDatabase,
    override val videoActions: VideoActions,
    private val navigator: DesktopNavigator
) : LibraryHost {

    override val theme: UiTheme get() = settings.uiTheme

    override val history: WatchHistory = object : WatchHistory {
        override fun entries(): Flow<List<HistoryEntry>> = db.observeHistory()
        override val isEnabled: Boolean get() = settings.current.keepWatchHistory
        override suspend fun remove(entry: HistoryEntry) = withContext(Dispatchers.IO) {
            db.removeHistoryEntry(entry.video.localId)
        }
        override suspend fun clear() = withContext(Dispatchers.IO) {
            db.clearHistory()
        }
    }

    override val playlists: Playlists = object : Playlists {
        override fun all(): Flow<List<PlaylistSummary>> = db.observePlaylists()
        override suspend fun watchLaterId(): Long = withContext(Dispatchers.IO) { db.watchLaterId() }
        override fun summary(playlistId: Long): Flow<PlaylistSummary?> = db.observePlaylistSummary(playlistId)
        override fun videos(playlistId: Long): Flow<List<VideoItem>> = db.observePlaylistVideos(playlistId)
        override suspend fun create(name: String): Long = withContext(Dispatchers.IO) { db.createPlaylist(name) }
        override suspend fun rename(playlistId: Long, name: String) = withContext(Dispatchers.IO) { db.renamePlaylist(playlistId, name) }
        override suspend fun delete(playlistId: Long) = withContext(Dispatchers.IO) { db.deletePlaylist(playlistId) }
        override suspend fun remove(playlistId: Long, video: VideoItem) = withContext(Dispatchers.IO) {
            db.removeFromPlaylist(playlistId, video.localId)
        }
        override suspend fun removeWatched(playlistId: Long): Int = withContext(Dispatchers.IO) {
            db.removeWatchedFromPlaylist(playlistId)
        }
        override suspend fun removeAll(playlistId: Long) = withContext(Dispatchers.IO) {
            db.removeAllFromPlaylist(playlistId)
        }
        override suspend fun setCover(playlistId: Long, video: VideoItem) = withContext(Dispatchers.IO) {
            db.setPlaylistCover(playlistId, video.thumbnailUrl)
        }
        override suspend fun shareLink(playlistId: Long): String = withContext(Dispatchers.IO) {
            db.playlistShareLink(playlistId)
        }
        override suspend fun removeBookmark(bookmarkId: Long) = withContext(Dispatchers.IO) {
            db.removeRemoteBookmarkById(bookmarkId)
        }
    }

    override val loved: LovedVideos = object : LovedVideos {
        override fun entries(): Flow<List<VideoItem>> = db.observeLoved()
        override fun isLoved(url: String): Flow<Boolean> = db.observeIsLoved(url)
        override suspend fun toggle(video: VideoItem): Boolean = withContext(Dispatchers.IO) { db.toggleLoved(video) }
        override suspend fun remove(video: VideoItem) = withContext(Dispatchers.IO) { db.removeLoved(video) }
        override suspend fun clear() = withContext(Dispatchers.IO) { db.clearLoved() }
    }

    override fun showScreen(activity: PlatformActivity, screen: PlatformFragment) {}
    override fun openSearch(activity: PlatformActivity) = navigator.push(DesktopRoute.Search(ServiceList.YouTube.serviceId))
    override fun openDownloads(activity: PlatformActivity) = navigator.push(DesktopRoute.Downloads)
    override fun openSettings(activity: PlatformActivity) = navigator.push(DesktopRoute.Settings)
    override fun openAbout(activity: PlatformActivity) = navigator.push(DesktopRoute.About)
    override fun openRemotePlaylist(activity: PlatformActivity, serviceId: Int, url: String, name: String) {
        navigator.push(DesktopRoute.RemotePlaylist(serviceId, url, name))
    }
}
