package org.cleanpipe.app.newui

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.fragment.app.Fragment
import org.cleanpipe.app.R
import org.cleanpipe.app.core.playback.queue.SinglePlayQueue
import org.cleanpipe.app.info_list.dialog.StreamDialogDefaultEntry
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
        StreamDialogDefaultEntry.APPEND_PLAYLIST.action.onClick(fragment, video.toStreamInfoItem())
    }

    override fun download(fragment: Fragment, video: VideoItem) {
        StreamDialogDefaultEntry.DOWNLOAD.action.onClick(fragment, video.toStreamInfoItem())
    }

    override fun openInBrowser(context: Context, video: VideoItem) {
        ShareUtils.openUrlInBrowser(context, video.url)
    }

    override fun markAsWatched(context: Context, video: VideoItem) {
        // Completes on its own; the lists update from the database.
        history.markAsWatched(video.toStreamInfoItem())
            .subscribe({}, { Log.e(TAG, "Could not mark ${video.url} as watched", it) })
    }

    override fun openChannel(fragment: Fragment, video: VideoItem) {
        StreamDialogDefaultEntry.SHOW_CHANNEL_DETAILS.action.onClick(fragment, video.toStreamInfoItem())
    }

    private companion object {
        const val TAG = "AppVideoActions"
    }
}
