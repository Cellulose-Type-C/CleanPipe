package org.cleanpipe.videopage

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import org.cleanpipe.videopage.data.StreamRepository
import org.cleanpipe.videopage.playback.PlaybackEngine
import org.cleanpipe.videopage.ui.PageController
import org.cleanpipe.videopage.ui.PageMode
import org.cleanpipe.videopage.ui.VideoPageOverlay

/**
 * Entry point of the video page.
 *
 * The app calls [install] once at startup with its [VideoPageHost], and [attach] in its main
 * screen, which gives the page a layer to live in: full screen while watching, a floating mini
 * player when minimized. [open] shows a video; [prefetch] can be called as early as a finger
 * touches a video in a list, so the page often has its data before it even opens.
 */
object VideoPage {
    /** Intent action that brings the page up (used by the media notification). */
    const val ACTION_SHOW_PAGE = "org.cleanpipe.videopage.SHOW_PAGE"

    @Volatile
    private var installedHost: VideoPageHost? = null

    internal val host: VideoPageHost
        get() = checkNotNull(installedHost) { "VideoPage.install() must be called before use" }

    fun install(host: VideoPageHost) {
        installedHost = host
    }

    /**
     * Adds the page layer to [container], which should cover the whole screen and sit above the
     * app's bottom navigation. [listener] hears how far the page is expanded, so the app can move
     * its navigation and make room for the mini player.
     */
    fun attach(activity: AppCompatActivity, container: ViewGroup, listener: LayerListener): PageLayer =
        VideoPageOverlay(activity, container, listener)

    fun open(context: Context, request: VideoRequest) {
        prefetch(request.serviceId, request.url)
        PageController.show(request)
        if (PageController.startedLayers == 0) {
            // Nothing can show the page right now (for example from the Play mode screen).
            val intent = host.mainScreenIntent(context).setAction(ACTION_SHOW_PAGE)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    /**
     * Plays [requests] one after another, starting with the one at [startIndex]. The page shows
     * each in turn; opening any other video ends the queue.
     */
    fun openQueue(context: Context, requests: List<VideoRequest>, startIndex: Int = 0) {
        val first = requests.getOrNull(startIndex) ?: return
        PlaybackEngine.setQueue(requests)
        open(context, first)
    }

    /**
     * Adds [request] to what is playing, after anything queued before it. When nothing plays, it
     * opens instead.
     */
    fun enqueue(context: Context, request: VideoRequest) {
        if (!PlaybackEngine.enqueue(request)) open(context, request)
    }

    /** Handles [ACTION_SHOW_PAGE]; returns true when the intent was meant for the page. */
    fun handleIntent(intent: Intent?): Boolean {
        if (intent?.action != ACTION_SHOW_PAGE) return false
        PageController.show.value?.let { PageController.show(it.request) }
        return true
    }

    fun prefetch(serviceId: Int, url: String) {
        StreamRepository.prefetch(serviceId, url)
    }

    /** Stops the video and closes the page, as the mini player's close button does. */
    fun close() {
        PlaybackEngine.release()
        PageController.close()
    }

    /**
     * Call it when another player of the app starts playing, such as Play mode, which has a page
     * of its own. The page stops its video, and the mini player goes away, as it only stands for a
     * video that plays in the page. A page the user is reading stays open.
     */
    fun onOtherPlaybackStarted() {
        if (PlaybackEngine.isInUse) PlaybackEngine.release()
        if (PageController.mode.value == PageMode.MINI) PageController.close()
    }

    /**
     * Call it when the device changes network, such as when a VPN is switched on or off: the links
     * of the streams that were loaded only work from the address that asked for them.
     */
    fun onNetworkChanged() {
        StreamRepository.clear()
    }

    /** Reloads metadata and thumbnails fetched for the previous account state. */
    fun onAccountChanged() {
        StreamRepository.clear()
    }
}

/** The attached page layer. */
interface PageLayer {
    /** Lets the page react to Back (close a panel, leave fullscreen, minimize). */
    fun handleBack(): Boolean
}

fun interface LayerListener {
    /**
     * @param expandFraction 0 while minimized, 1 while fully open, in between while dragging
     * @param miniPlayerShown whether the page is visible at all (as page or mini player)
     */
    fun onLayerChanged(expandFraction: Float, miniPlayerShown: Boolean)
}
