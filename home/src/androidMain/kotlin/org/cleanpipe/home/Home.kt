package org.cleanpipe.home

import androidx.fragment.app.Fragment
import org.cleanpipe.home.ui.ExploreScreen
import org.cleanpipe.home.ui.HomeScreen

/**
 * Entry point of the Home tab.
 *
 * The app calls [install] once at startup with its [HomeHost], then shows [newScreen] as the first
 * tab. The screen has its own top bar, so the app hides its toolbar while it is shown (see
 * [isHomeScreen]).
 */
actual object Home {
    @Volatile
    private var installedHost: HomeHost? = null

    internal actual val host: HomeHost
        get() = checkNotNull(installedHost) { "Home.install() must be called before use" }

    actual fun install(host: HomeHost) {
        installedHost = host
    }

    fun newScreen(): Fragment = HomeScreen()

    fun newExploreScreen(): Fragment = ExploreScreen()

    fun isExploreScreen(fragment: Fragment?): Boolean = fragment is ExploreScreen

    fun isHomeScreen(fragment: Fragment?): Boolean = fragment is HomeScreen
}
