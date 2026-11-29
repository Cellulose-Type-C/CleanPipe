package org.schabi.newpipe.core.navigation

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import org.schabi.newpipe.util.NavigationHelper

/** Compatibility implementation while screens migrate to typed navigation routes. */
class FragmentAppNavigator : AppNavigator {
    override fun openHome(manager: FragmentManager) {
        NavigationHelper.openMainFragment(manager)
    }

    override fun openTab(manager: FragmentManager, screen: Fragment, tag: String) {
        NavigationHelper.openTab(manager, screen, tag)
    }

    override fun showScreen(manager: FragmentManager, screen: Fragment) {
        NavigationHelper.showScreen(manager, screen)
    }

    override fun openSearch(manager: FragmentManager, serviceId: Int, query: String) {
        NavigationHelper.openSearchFragment(manager, serviceId, query)
    }

    override fun openChannel(manager: FragmentManager, serviceId: Int, url: String, name: String) {
        NavigationHelper.openChannelFragment(manager, serviceId, url, name)
    }

    override fun openPlaylist(manager: FragmentManager, serviceId: Int, url: String, name: String) {
        NavigationHelper.openPlaylistFragment(manager, serviceId, url, name)
    }
}
