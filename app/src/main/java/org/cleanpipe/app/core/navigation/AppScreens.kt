package org.cleanpipe.app.core.navigation

import androidx.fragment.app.Fragment
import org.cleanpipe.app.librarypage.RemotePlaylistFragment
import org.cleanpipe.channel.ChannelPage
import org.cleanpipe.home.Home
import org.cleanpipe.library.Library
import org.cleanpipe.search.Search
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.upnext.UpNext

/** The app's only route-to-screen mapping. Feature modules remain independent of :app. */
internal object AppScreens {
    fun tabRoot(tab: AppTab): Fragment = when (tab) {
        AppTab.HOME -> Home.newScreen()
        AppTab.EXPLORE -> Home.newExploreScreen()
        AppTab.SUBSCRIPTIONS -> Subscriptions.newScreen()
        AppTab.UP_NEXT -> UpNext.newScreen()
        AppTab.LIBRARY -> Library.newScreen()
    }

    fun detail(route: AppRoute): Fragment = when (route) {
        is AppRoute.Search -> Search.newScreen(route.serviceId, route.query)
        is AppRoute.Channel -> ChannelPage.newScreen(route.serviceId, route.url, route.title)
        is AppRoute.RemotePlaylist -> RemotePlaylistFragment.newInstance(route.serviceId, route.url, route.title)
        is AppRoute.Content -> route.screen
    }
}
