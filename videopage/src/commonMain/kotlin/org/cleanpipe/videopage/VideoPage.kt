package org.cleanpipe.videopage

import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.videopage.data.StreamRepository
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.cleanpipe.videopage.ui.PageController
import org.cleanpipe.videopage.ui.PageMode
import kotlin.concurrent.Volatile

internal object VideoPageState {
    @Volatile
    private var installedHost: VideoPageHost? = null

    val host: VideoPageHost
        get() = checkNotNull(installedHost) { "VideoPage.install() must be called before use" }

    fun install(host: VideoPageHost) {
        installedHost = host
    }
}

/**
 * Entry point of the video page.
 *
 * The app calls [install] once at startup with its [VideoPageHost]. [open] shows a video;
 * [prefetch] can be called as early as a finger touches a video in a list, so the page often
 * has its data before it even opens.
 */
expect object VideoPage {
    /** Intent action that brings the page up (used by the media notification on Android). */
    val ACTION_SHOW_PAGE: String

    internal val host: VideoPageHost

    fun install(host: VideoPageHost)

    fun open(context: PlatformContext, request: VideoRequest)

    /**
     * Plays [requests] one after another, starting with the one at [startIndex]. The page shows
     * each in turn; opening any other video ends the queue.
     */
    fun openQueue(context: PlatformContext, requests: List<VideoRequest>, startIndex: Int = 0)

    /**
     * Adds [request] to what is playing, after anything queued before it. When nothing plays, it
     * opens instead.
     */
    fun enqueue(context: PlatformContext, request: VideoRequest)

    fun prefetch(serviceId: Int, url: String)

    /** Stops the video and closes the page, as the mini player's close button does. */
    fun close()

    /**
     * Call it when another player of the app starts playing, such as Play mode, which has a page
     * of its own. The page stops its video, and the mini player goes away, as it only stands for a
     * video that plays in the page. A page the user is reading stays open.
     */
    fun onOtherPlaybackStarted()

    /**
     * Call it when the device changes network, such as when a VPN is switched on or off: the links
     * of the streams that were loaded only work from the address that asked for them.
     */
    fun onNetworkChanged()

    /** Reloads metadata and thumbnails fetched for the previous account state. */
    fun onAccountChanged()
}

internal object VideoPageShared {
    fun openQueue(context: PlatformContext, requests: List<VideoRequest>, startIndex: Int) {
        val first = requests.getOrNull(startIndex) ?: return
        PlaybackEngine.setQueue(requests)
        VideoPage.open(context, first)
    }

    fun enqueue(context: PlatformContext, request: VideoRequest) {
        if (!PlaybackEngine.enqueue(request)) VideoPage.open(context, request)
    }

    fun prefetch(serviceId: Int, url: String) {
        StreamRepository.prefetch(serviceId, url)
    }

    fun close() {
        PlaybackEngine.release()
        PageController.close()
    }

    fun onOtherPlaybackStarted() {
        if (PlaybackEngine.isInUse) PlaybackEngine.release()
        if (PageController.mode.value == PageMode.MINI) PageController.close()
    }

    fun onNetworkChanged() {
        StreamRepository.clear()
    }

    fun onAccountChanged() {
        StreamRepository.clear()
    }
}

/** The attached page layer. */
interface PageLayer {
    /** Lets the page react to Back (close a panel, leave fullscreen, minimize). */
    fun handleBack(): Boolean

    /** Shifts the floating mini player downward in pixels when bottom chrome hides. */
    fun setMiniBottomOffsetPx(offsetPx: Float) {}
}

fun interface LayerListener {
    /**
     * @param expandFraction 0 while minimized, 1 while fully open, in between while dragging
     * @param miniPlayerShown whether the page is visible at all (as page or mini player)
     */
    fun onLayerChanged(expandFraction: Float, miniPlayerShown: Boolean)
}
