package org.cleanpipe.upnext

import androidx.fragment.app.Fragment
import org.cleanpipe.upnext.ui.UpNextScreen

/**
 * Entry point of the Up next tab: the music queue in full screen.
 *
 * The app calls [install] once at startup with its [UpNextHost], then shows [newScreen] as a
 * bottom navigation tab. The screen has its own top bar, so the app hides its toolbar while it is
 * shown (see [isUpNextScreen]).
 */
object UpNext {
    @Volatile
    private var installedHost: UpNextHost? = null

    internal val host: UpNextHost
        get() = checkNotNull(installedHost) { "UpNext.install() must be called before use" }

    fun install(host: UpNextHost) {
        installedHost = host
    }

    fun newScreen(): Fragment = UpNextScreen()

    fun isUpNextScreen(fragment: Fragment?): Boolean = fragment is UpNextScreen
}
