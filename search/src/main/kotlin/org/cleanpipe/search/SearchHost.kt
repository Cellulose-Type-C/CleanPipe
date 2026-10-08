package org.cleanpipe.search

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.fragment.app.Fragment
import kotlinx.coroutines.flow.Flow
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItem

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

    /** Opens a video from the results. */
    fun openVideo(context: Context, item: StreamInfoItem)

    /** Called the moment a finger touches a video, so that its page can start loading early. */
    fun prefetchVideo(item: StreamInfoItem) {}

    fun openChannel(activity: Activity, serviceId: Int, url: String, name: String)

    fun openPlaylist(activity: Activity, serviceId: Int, url: String, name: String)

    /** Shows the app's menu for a video (queue, background, download, share…). */
    fun showVideoMenu(fragment: Fragment, item: StreamInfoItem)

    /**
     * When [text] is a link the app can open itself (a video, channel or playlist URL), returns
     * the intent that opens it; null for an ordinary search. Called off the main thread.
     */
    suspend fun linkIntent(context: Context, text: String): Intent?

    /**
     * Gives the app a chance to handle a loading error itself (for example a reCAPTCHA).
     * Returns true when it did; the screen then only offers a retry.
     */
    fun handleLoadError(activity: Activity, error: Throwable): Boolean
}

interface SearchPreferences {
    val theme: SearchTheme

    /** Suggestions from the user's own search history. */
    val showHistorySuggestions: Boolean

    /** Suggestions from the service, fetched while typing. */
    val showRemoteSuggestions: Boolean
}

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
