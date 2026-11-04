package org.cleanpipe.ui

import android.content.Context
import androidx.fragment.app.Fragment

/**
 * What the new screens can do with a video, implemented by the app on top of its players, dialogs
 * and storage. The screens never touch those directly.
 */
interface VideoActions {
    /** Opens the video page. */
    fun open(context: Context, video: VideoItem)

    /** Plays [videos] one after another, starting with the one at [startIndex]. */
    fun playAll(context: Context, videos: List<VideoItem>, startIndex: Int = 0)

    /** Starts loading the video's details, called as soon as a finger touches a video. */
    fun prefetch(video: VideoItem)

    fun playInPlayMode(fragment: Fragment, video: VideoItem)

    fun playInPopup(fragment: Fragment, video: VideoItem)

    /** Adds to the active or saved Play Mode queue without changing playback. */
    fun addToQueue(context: Context, video: VideoItem)

    /** Lets the user pick a playlist (or make one) for the video. */
    fun saveToPlaylist(fragment: Fragment, video: VideoItem)

    fun download(fragment: Fragment, video: VideoItem)

    fun openInBrowser(context: Context, video: VideoItem)

    fun markAsWatched(context: Context, video: VideoItem)

    fun openChannel(fragment: Fragment, video: VideoItem)
}
