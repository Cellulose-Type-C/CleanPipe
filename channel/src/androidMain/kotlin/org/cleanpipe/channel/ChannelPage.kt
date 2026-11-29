package org.cleanpipe.channel

import android.os.Bundle
import androidx.fragment.app.Fragment
import org.cleanpipe.channel.ui.ChannelScreen

/**
 * Entry point of the channel page.
 *
 * The app calls [install] once at startup with its [ChannelHost], then shows [newScreen] for any
 * channel. The page has its own top bar, so the app hides its toolbar while it is shown (see
 * [isChannelScreen]).
 */
actual object ChannelPage {
    @Volatile
    private var installedHost: ChannelHost? = null

    internal actual val host: ChannelHost
        get() = checkNotNull(installedHost) { "ChannelPage.install() must be called before use" }

    actual fun install(host: ChannelHost) {
        installedHost = host
    }

    /** The page of the channel at [url]; [name] is shown until the channel has loaded. */
    fun newScreen(serviceId: Int, url: String, name: String): Fragment = ChannelScreen().apply {
        arguments = Bundle().apply {
            putInt(ARG_SERVICE_ID, serviceId)
            putString(ARG_URL, url)
            putString(ARG_NAME, name)
        }
    }

    fun isChannelScreen(fragment: Fragment?): Boolean = fragment is ChannelScreen

    actual const val ARG_SERVICE_ID = "serviceId"
    actual const val ARG_URL = "url"
    actual const val ARG_NAME = "name"
}
