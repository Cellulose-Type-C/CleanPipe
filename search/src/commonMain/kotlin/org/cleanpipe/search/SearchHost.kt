package org.cleanpipe.search

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.cleanpipe.ui.CountryFilterResult
import org.cleanpipe.ui.CountryLocationController
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.platform.PlatformIntent
import org.cleanpipe.extractor.InfoItem
import org.cleanpipe.extractor.channel.ChannelInfoItem
import org.cleanpipe.extractor.stream.StreamInfoItem

/**
 * Everything the search screen needs from the app it lives in.
 *
 * The screen never touches app classes directly; the app implements this interface (and the
 * smaller ones below) on top of its own storage, settings and screens.
 */
interface SearchHost {
    val preferences: SearchPreferences
    val history: SearchHistoryGateway
    val subscriptions: ChannelSubscriptions
    val country: CountryLocationController get() = CountryLocationController.NoOp

    /** The app's video actions, used by the result menu. */
    val videoActions: VideoActions

    /**
     * Ranks, supplements (if the service ignores {@code gl} from another IP), and filters search
     * results according to the active content country and accuracy mode.
     */
    suspend fun filterResultsForCountry(
        serviceId: Int,
        query: String,
        contentFilter: String?,
        items: List<InfoItem>
    ): CountryFilterResult<InfoItem> = filterResultsForCountry(items)

    /** Ranks or filters search results according to the active content country and mode. */
    suspend fun filterResultsForCountry(items: List<InfoItem>): CountryFilterResult<InfoItem> =
        CountryFilterResult(items)

    /** Opens a video from the results. */
    fun openVideo(context: PlatformContext, item: StreamInfoItem)

    /** Called the moment a finger touches a video, so that its page can start loading early. */
    fun prefetchVideo(item: StreamInfoItem) {}

    fun openChannel(activity: PlatformActivity, serviceId: Int, url: String, name: String)

    fun openPlaylist(activity: PlatformActivity, serviceId: Int, url: String, name: String)

    /**
     * When [text] is a link the app can open itself (a video, channel or playlist URL), returns
     * the intent that opens it; null for an ordinary search. Called off the main thread.
     */
    suspend fun linkIntent(context: PlatformContext, text: String): PlatformIntent?

    /** Opens a resolved link intent when used outside Fragment-based navigation. */
    fun openLinkIntent(activity: PlatformActivity, intent: PlatformIntent) {}

    /**
     * Gives the app a chance to handle a loading error itself (for example a reCAPTCHA).
     * Returns true when it did; the screen then only offers a retry.
     */
    fun handleLoadError(activity: PlatformActivity, error: Throwable): Boolean
}

interface SearchPreferences {
    val theme: SearchTheme

    /** Suggestions from the user's own search history. */
    val showHistorySuggestions: Boolean

    /** Suggestions from the service, fetched while typing. */
    val showRemoteSuggestions: Boolean

    /** Display search results as large YouTube-style full-width video cards. */
    val showSearchAsYoutube: StateFlow<Boolean>
        get() = DefaultShowSearchAsYoutube
}

private val DefaultShowSearchAsYoutube = MutableStateFlow(false)

enum class SearchTheme { LIGHT, DARK, BLACK }

interface SearchHistoryGateway {
    /**
     * Past searches that start with or contain [query] (all recent ones when it is empty),
     * newest first.
     */
    suspend fun matching(query: String, limit: Int): List<String>

    /** Remembers a search, if the user keeps a search history. */
    suspend fun record(serviceId: Int, query: String)

    suspend fun remove(query: String)

    suspend fun clear()

    /**
     * How far the user has watched each of [items], as a fraction of its duration, keyed by URL.
     * Items without progress are left out.
     */
    suspend fun watchProgress(items: List<StreamInfoItem>): Map<String, Float>
}

interface ChannelSubscriptions {
    /** Emits whether the user is subscribed to the channel, and again whenever that changes. */
    fun observe(serviceId: Int, channelUrl: String): Flow<Boolean>

    suspend fun subscribe(item: ChannelInfoItem)

    suspend fun unsubscribe(serviceId: Int, channelUrl: String)
}
