package org.cleanpipe.videopage

import android.app.Activity
import android.content.Intent
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.videopage.ui.PageController
import org.cleanpipe.videopage.ui.VideoPageOverlay

actual object VideoPage {
    actual val ACTION_SHOW_PAGE: String = "org.cleanpipe.videopage.SHOW_PAGE"
    const val EXTRA_OPEN_VIDEO_PAGE: String = "org.cleanpipe.videopage.OPEN_VIDEO_PAGE"

    internal actual val host: VideoPageHost
        get() = VideoPageState.host

    actual fun install(host: VideoPageHost) {
        VideoPageState.install(host)
    }

    /**
     * Adds the page layer to [container], which should cover the whole screen and sit above the
     * app's bottom navigation. [listener] hears how far the page is expanded, so the app can move
     * its navigation and make room for the mini player.
     */
    fun attach(activity: AppCompatActivity, container: ViewGroup, listener: LayerListener): PageLayer =
        VideoPageOverlay(activity, container, listener)

    actual fun open(context: PlatformContext, request: VideoRequest) {
        VideoPopup.dismissOverlayOnly()
        prefetch(request.serviceId, request.url)
        PageController.show(request)
        if (PageController.startedLayers == 0) {
            // Nothing can show the page right now (for example from the Play mode screen).
            val intent = host.mainScreenIntent(context)
                .setAction(ACTION_SHOW_PAGE)
                .putExtra(EXTRA_OPEN_VIDEO_PAGE, true)
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    actual fun openQueue(context: PlatformContext, requests: List<VideoRequest>, startIndex: Int) {
        VideoPageShared.openQueue(context, requests, startIndex)
    }

    actual fun enqueue(context: PlatformContext, request: VideoRequest) {
        VideoPageShared.enqueue(context, request)
    }

    /** Handles [ACTION_SHOW_PAGE]; returns true when the intent was meant for the page. */
    fun handleIntent(intent: Intent?): Boolean {
        if (intent?.action != ACTION_SHOW_PAGE) return false
        PageController.show.value?.let { PageController.show(it.request) }
        return true
    }

    actual fun prefetch(serviceId: Int, url: String) = VideoPageShared.prefetch(serviceId, url)

    actual fun close() = VideoPageShared.close()

    actual fun onOtherPlaybackStarted() = VideoPageShared.onOtherPlaybackStarted()

    actual fun onNetworkChanged() = VideoPageShared.onNetworkChanged()

    actual fun onAccountChanged() = VideoPageShared.onAccountChanged()
}
