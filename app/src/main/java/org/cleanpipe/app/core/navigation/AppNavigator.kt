package org.cleanpipe.app.core.navigation

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity

/** A root destination whose content and detail history belong to that tab, not to Home. */
enum class AppTab {
    HOME,
    EXPLORE,
    SUBSCRIPTIONS,
    UP_NEXT,
    LIBRARY
}

/**
 * Small routes used by feature hosts. Content screens have small, durable arguments; extractor
 * graphs never become navigation state.
 */
sealed interface AppRoute {
    data class Search(val serviceId: Int, val query: String = "") : AppRoute
    data class Channel(val serviceId: Int, val url: String, val title: String) : AppRoute
    data class RemotePlaylist(val serviceId: Int, val url: String, val title: String) : AppRoute
    data class Comments(val comment: org.cleanpipe.extractor.comments.CommentsInfoItem) : AppRoute
    data class Content(val screen: Fragment) : AppRoute
}

/** The navigation surface supplied by the Android shell, never a static fragment back stack. */
interface AppNavigator {
    fun selectTab(activity: FragmentActivity, tab: AppTab)
    fun open(activity: FragmentActivity, route: AppRoute)
    fun openSearch(activity: FragmentActivity, serviceId: Int, query: String = "") = open(activity, AppRoute.Search(serviceId, query))

    fun openChannel(activity: FragmentActivity, serviceId: Int, url: String, name: String) = open(activity, AppRoute.Channel(serviceId, url, name))

    fun openPlaylist(activity: FragmentActivity, serviceId: Int, url: String, name: String) = open(activity, AppRoute.RemotePlaylist(serviceId, url, name))

    fun showScreen(activity: FragmentActivity, screen: Fragment) = open(activity, AppRoute.Content(screen))
}

/** Entry point used by feature adapters and Android intent handling. */
fun FragmentActivity.appNavigator(): AppNavigator = (this as? MainNavigationHost)?.navigator
    ?: error("${javaClass.name} does not host CleanPipe navigation")

/** Implemented only by the app shell. */
interface MainNavigationHost {
    val navigator: AppNavigator
}
