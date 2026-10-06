package org.schabi.newpipe.newui

import android.content.Context
import android.util.Log
import androidx.fragment.app.Fragment
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.videopage.VideoPage
import org.schabi.newpipe.info_list.dialog.StreamDialogDefaultEntry
import org.schabi.newpipe.local.history.HistoryRecordManager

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

    override fun playInBackground(fragment: Fragment, video: VideoItem) {
        StreamDialogDefaultEntry.START_HERE_ON_BACKGROUND.action.onClick(fragment, video.toStreamInfoItem())
    }

    override fun playInPopup(fragment: Fragment, video: VideoItem) {
        StreamDialogDefaultEntry.START_HERE_ON_POPUP.action.onClick(fragment, video.toStreamInfoItem())
    }

    override fun addToQueue(context: Context, video: VideoItem) {
        VideoPage.enqueue(context, video.toVideoRequest())
    }

    override fun saveToPlaylist(fragment: Fragment, video: VideoItem) {
        StreamDialogDefaultEntry.APPEND_PLAYLIST.action.onClick(fragment, video.toStreamInfoItem())
    }

    override fun download(fragment: Fragment, video: VideoItem) {
        StreamDialogDefaultEntry.DOWNLOAD.action.onClick(fragment, video.toStreamInfoItem())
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
