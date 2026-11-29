package org.cleanpipe.desktop.hosts

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.desktop.data.DesktopMetadataCache
import org.cleanpipe.desktop.data.toVideoRequest
import org.cleanpipe.desktop.downloads.DesktopDownloadManager
import org.cleanpipe.desktop.ui.DesktopNavigator
import org.cleanpipe.desktop.ui.DesktopRoute
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.isWebUri
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.platform.openWebLink
import org.cleanpipe.ui.platform.showToast
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.playback.PlaybackEngine

internal class DesktopVideoActions(
    private val context: PlatformContext,
    private val db: DesktopDatabase,
    private val metadata: DesktopMetadataCache,
    private val downloads: DesktopDownloadManager,
    private val navigator: DesktopNavigator,
    private val playMode: DesktopPlayModeController
) : VideoActions {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun open(context: PlatformContext, video: VideoItem) {
        VideoPage.open(context, video.toVideoRequest())
    }

    override fun playAll(context: PlatformContext, videos: List<VideoItem>, startIndex: Int) {
        VideoPage.openQueue(context, videos.map(VideoItem::toVideoRequest), startIndex)
    }

    override fun prefetch(video: VideoItem) {
        VideoPage.prefetch(video.serviceId, video.url)
    }

    override fun playInPlayMode(fragment: PlatformFragment, video: VideoItem) {
        playMode.playSingle(context, video)
        navigator.showPlayMode = true
    }

    override fun playInPopup(fragment: PlatformFragment, video: VideoItem) {
        // Desktop plays inside the unified mini-player / VideoPage layer cleanly.
        VideoPage.open(context, video.toVideoRequest())
    }

    override fun addToQueue(context: PlatformContext, video: VideoItem) {
        scope.launch {
            val added = runCatching {
                val info = metadata.getStreamInfo(video.serviceId, video.url)
                PlaybackEngine.enqueueShared(video.toVideoRequest(), info)
            }.getOrDefault(false)
            showToast(
                context,
                if (added) "Added to Play Mode queue" else "Start Play Mode first"
            )
        }
    }

    override fun saveToPlaylist(fragment: PlatformFragment, video: VideoItem) {
        navigator.addToPlaylistTarget = video
    }

    override fun download(fragment: PlatformFragment, video: VideoItem) {
        downloads.openSetup(video.serviceId, video.url, video.title)
    }

    override fun openInBrowser(context: PlatformContext, video: VideoItem) {
        if (isWebUri(video.url)) openWebLink(context, video.url)
    }

    override fun markAsWatched(context: PlatformContext, video: VideoItem) {
        scope.launch {
            db.markViewed(video.serviceId, video.url, video = video)
            if (video.durationSeconds > 0) {
                db.upsertStream(video)
                val fullMs = video.durationSeconds * 1000L
                val info = runCatching { metadata.getStreamInfo(video.serviceId, video.url) }.getOrNull()
                if (info != null) db.saveProgress(info, fullMs)
            }
            showToast(context, "Marked as watched")
        }
    }

    override fun openChannel(fragment: PlatformFragment, video: VideoItem) {
        val url = video.channelUrl ?: return
        navigator.push(DesktopRoute.Channel(video.serviceId, url, video.channelName))
    }
}
