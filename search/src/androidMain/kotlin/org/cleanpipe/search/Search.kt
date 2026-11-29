package org.cleanpipe.search

import androidx.fragment.app.Fragment
import org.cleanpipe.search.ui.SearchScreen

/**
 * Entry point of the search screen.
 *
 * The app calls [install] once at startup with its [SearchHost], then shows [newScreen] wherever
 * it used to show its old search. The screen has its own top bar, so the app hides its toolbar
 * while a [SearchScreen] is on top (see [isSearchScreen]).
 */
actual object Search {
    @Volatile
    private var installedHost: SearchHost? = null

    internal actual val host: SearchHost
        get() = checkNotNull(installedHost) { "Search.install() must be called before use" }

    actual fun install(host: SearchHost) {
        installedHost = host
    }

    /**
     * A new search screen for [serviceId]. With a non-empty [query] it searches right away;
     * otherwise it opens with the keyboard up and the recent searches listed.
     */
    fun newScreen(serviceId: Int, query: String = ""): Fragment = SearchScreen.newInstance(serviceId, query)

    /** Whether [fragment] is a search screen, so the app knows when to hide its own toolbar. */
    fun isSearchScreen(fragment: Fragment?): Boolean = fragment is SearchScreen
}
