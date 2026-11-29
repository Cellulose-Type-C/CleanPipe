package org.cleanpipe.ui

import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.platform.PlatformFragment

/**
 * What the new screens can do with a video, implemented by the app on top of its players, dialogs
 * and storage. The screens never touch those directly.
 */
interface VideoActions {
    /** Opens the video page. */
    fun open(context: PlatformContext, video: VideoItem)

    /** Plays [videos] one after another, starting with the one at [startIndex]. */
    fun playAll(context: PlatformContext, videos: List<VideoItem>, startIndex: Int = 0)

    /** Starts loading the video's details, called as soon as a finger touches a video. */
    fun prefetch(video: VideoItem)

    fun playInPlayMode(fragment: PlatformFragment, video: VideoItem)

    fun playInPopup(fragment: PlatformFragment, video: VideoItem)

    /** Adds to the active or saved Play Mode queue without changing playback. */
    fun addToQueue(context: PlatformContext, video: VideoItem)

    /** Lets the user pick a playlist (or make one) for the video. */
    fun saveToPlaylist(fragment: PlatformFragment, video: VideoItem)

    fun download(fragment: PlatformFragment, video: VideoItem)

    fun openInBrowser(context: PlatformContext, video: VideoItem)

    fun markAsWatched(context: PlatformContext, video: VideoItem)

    fun openChannel(fragment: PlatformFragment, video: VideoItem)
}
