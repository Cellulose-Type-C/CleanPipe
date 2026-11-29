package org.cleanpipe.home

import kotlinx.coroutines.flow.Flow
import org.cleanpipe.ui.CountryLocationController
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.feed.SubscriptionFeed
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.theme.UiTheme

/**
 * Everything Home needs from the app it lives in. The screen never touches app classes directly;
 * the app implements this on top of its own feed, settings and screens.
 */
interface HomeHost {
    val context: PlatformContext
    val theme: UiTheme
    val country: CountryLocationController get() = CountryLocationController.NoOp
    val videoActions: VideoActions
    val feed: SubscriptionFeed
    val explore: ExploreSource
    val homeplays: HomeplaysSource
    val adaptive: HomeAdaptiveSource

    fun homeplaysSettings(): Flow<HomeplaysSettings>

    /** Saves the choices and enables Homeplays. */
    fun saveHomeplays(settings: HomeplaysSettings)

    fun setHomeplaysEnabled(enabled: Boolean)

    /** Deletes the choices and the saved feed; leaves subscriptions and playback alone. */
    fun resetHomeplays()

    fun homeplaysCache(): HomeplaysCache?

    fun saveHomeplaysCache(cache: HomeplaysCache)

    /** Hides the one-time explanation shown to users who had subscriptions on Home. */
    fun dismissLegacyHomeplaysNotice()

    /** Switches to the Subscriptions tab. */
    fun openSubscriptions(activity: PlatformActivity)

    fun openSearch(activity: PlatformActivity)

    /** Opens the page of a channel. */
    fun openChannel(activity: PlatformActivity, serviceId: Int, url: String, name: String)

    /** Switches to the Explore tab. */
    fun openExplore(activity: PlatformActivity)

    fun openSettings(activity: PlatformActivity)

    /** Opens the screen that imports subscriptions from YouTube or a backup. */
    fun openImport(activity: PlatformActivity)
}

/** Where Home gets adaptive search queries based on what the user normally watches. */
interface HomeAdaptiveSource {
    /**
     * Search queries representing what the user normally watches, ordered from strongest to weakest.
     * Empty when watch history is disabled, empty, or adaptation is off.
     */
    suspend fun normallyWatchedQueries(): List<String>
}
