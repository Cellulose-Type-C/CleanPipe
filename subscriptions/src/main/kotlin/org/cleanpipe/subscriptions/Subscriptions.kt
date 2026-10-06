package org.cleanpipe.subscriptions

import androidx.fragment.app.Fragment
import org.cleanpipe.subscriptions.ui.ChannelsScreen
import org.cleanpipe.subscriptions.ui.GroupScreen
import org.cleanpipe.subscriptions.ui.ImportScreen
import org.cleanpipe.subscriptions.ui.SubscriptionsScreen

/**
 * Entry point of the Subscriptions tab and its pages (the channel list, a group's editor, import
 * and export).
 *
 * The app calls [install] once at startup with its [SubscriptionsHost], then shows [newScreen] as
 * the Subscriptions tab. Every page has its own top bar, so the app hides its toolbar while one is
 * shown (see [isSubscriptionsScreen]).
 */
object Subscriptions {
    @Volatile
    private var installedHost: SubscriptionsHost? = null

    internal val host: SubscriptionsHost
        get() = checkNotNull(installedHost) { "Subscriptions.install() must be called before use" }

    fun install(host: SubscriptionsHost) {
        installedHost = host
    }

    fun newScreen(): Fragment = SubscriptionsScreen()

    /** The list of every followed channel. */
    fun channelsScreen(): Fragment = ChannelsScreen()

    /** Bringing channels in from a file or a link, and saving them to a file. */
    fun importScreen(): Fragment = ImportScreen()

    /** The editor of a group, a new one when [groupId] is null. */
    fun groupScreen(groupId: Long? = null): Fragment = GroupScreen.of(groupId)

    /** Whether [fragment] is the Subscriptions tab itself (not one of its pages). */
    fun isSubscriptionsTab(fragment: Fragment?): Boolean = fragment is SubscriptionsScreen

    /** Whether [fragment] is the Subscriptions tab or one of its pages. */
    fun isSubscriptionsScreen(fragment: Fragment?): Boolean =
        fragment is SubscriptionsScreen || fragment is ChannelsScreen || fragment is GroupScreen || fragment is ImportScreen
}
