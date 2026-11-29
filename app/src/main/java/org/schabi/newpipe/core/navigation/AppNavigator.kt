package org.schabi.newpipe.core.navigation

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager

/** Initial navigation boundary. Implementations may retain the existing fragment back stack. */
interface AppNavigator {
    fun openHome(manager: FragmentManager)
    fun openTab(manager: FragmentManager, screen: Fragment, tag: String)
    fun showScreen(manager: FragmentManager, screen: Fragment)
    fun openSearch(manager: FragmentManager, serviceId: Int, query: String)
    fun openChannel(manager: FragmentManager, serviceId: Int, url: String, name: String)
    fun openPlaylist(manager: FragmentManager, serviceId: Int, url: String, name: String)
}
