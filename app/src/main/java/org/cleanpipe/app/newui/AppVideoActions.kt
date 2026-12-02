package org.cleanpipe.app.newui

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.fragment.app.Fragment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.cleanpipe.app.R
import org.cleanpipe.app.core.playback.queue.SinglePlayQueue
import org.cleanpipe.app.database.stream.model.StreamEntity
import org.cleanpipe.app.download.DownloadDialogLauncher
import org.cleanpipe.app.local.dialog.AddToPlaylistSheet
import org.cleanpipe.app.local.history.HistoryRecordManager
import org.cleanpipe.app.util.NavigationHelper
import org.cleanpipe.app.util.enqueueInPlayMode
import org.cleanpipe.app.util.external_communication.ShareUtils
import org.cleanpipe.app.util.play
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.videopage.VideoPage

/**
 * The new screens' video menu and taps, carried out with the new video page where it can, and
 * with the app's players and dialogs for the rest.
 */
class AppVideoActions(context: Context) : VideoActions {
    private val app = context.applicationContext
    private val history by lazy { HistoryRecordManager(app) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun open(context: Context, video: VideoItem) {
        VideoPage.open(context, video.toVideoRequest())
    }

    override fun playAll(context: Context, videos: List<VideoItem>, startIndex: Int) {
        VideoPage.openQueue(context, videos.map { it.toVideoRequest() }, startIndex)
    }

    override fun prefetch(video: VideoItem) {
        VideoPage.prefetch(video.serviceId, video.url)
    }

    override fun playInPlayMode(fragment: Fragment, video: VideoItem) {
        NavigationHelper.playInPlayMode(fragment.requireContext(), SinglePlayQueue(video.toStreamInfoItem()), true)
    }

    override fun playInPopup(fragment: Fragment, video: VideoItem) {
        val context = fragment.activity ?: fragment.requireContext()
        org.cleanpipe.videopage.VideoPopup.openQueue(context, listOf(video.toVideoRequest()), 0)
    }

    override fun addToQueue(context: Context, video: VideoItem) {
        val message = if (SinglePlayQueue(video.toStreamInfoItem()).enqueueInPlayMode(context)) {
            R.string.play_mode_added_to_queue
        } else {
            R.string.play_mode_queue_unavailable
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    override fun saveToPlaylist(fragment: Fragment, video: VideoItem) {
        AddToPlaylistSheet.show(fragment, listOf(StreamEntity(video.toStreamInfoItem())))
    }

    override fun download(fragment: Fragment, video: VideoItem) {
        DownloadDialogLauncher.show(fragment.requireActivity(), video.serviceId, video.url)
    }

    override fun openInBrowser(context: Context, video: VideoItem) {
        ShareUtils.openUrlInBrowser(context, video.url)
    }

    override fun markAsWatched(context: Context, video: VideoItem) {
        scope.launch {
            runCatching { history.markAsWatched(video.toStreamInfoItem()) }
                .onFailure { Log.e(TAG, "Could not mark ${video.url} as watched", it) }
        }
    }

    override fun openChannel(fragment: Fragment, video: VideoItem) {
        val item = video.toStreamInfoItem()
        val uploaderUrl = item.uploaderUrl
        if (!uploaderUrl.isNullOrEmpty()) {
            NavigationHelper.openChannelFragmentUsingIntent(
                fragment.requireActivity(),
                video.serviceId,
                uploaderUrl,
                item.uploaderName.orEmpty()
            )
        }
    }

    private companion object {
        const val TAG = "AppVideoActions"
    }
}
