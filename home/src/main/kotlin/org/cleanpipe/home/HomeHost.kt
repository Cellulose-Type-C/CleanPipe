package org.cleanpipe.home

import android.app.Activity
import kotlinx.coroutines.flow.Flow
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.feed.SubscriptionFeed
import org.cleanpipe.ui.theme.UiTheme

/**
 * Everything Home needs from the app it lives in. The screen never touches app classes directly;
 * the app implements this on top of its own feed, settings and screens.
 */
interface HomeHost {
    val theme: UiTheme
    val videoActions: VideoActions
    val feed: SubscriptionFeed
    val explore: ExploreSource

    /** Whether Home shows the subscription feed (the "Subscriptions on Home" setting). */
    fun feedOnHome(): Flow<Boolean>

    fun setFeedOnHome(enabled: Boolean)

    fun openSearch(activity: Activity)

    /** Opens the page of a channel. */
    fun openChannel(activity: Activity, serviceId: Int, url: String, name: String)

    /** Switches to the Explore tab. */
    fun openExplore(activity: Activity)

    fun openSettings(activity: Activity)

    /** Opens the screen that imports subscriptions from YouTube or a backup. */
    fun openImport(activity: Activity)
}
