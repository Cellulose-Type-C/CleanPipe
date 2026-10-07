package org.schabi.newpipe.homepage

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import org.cleanpipe.home.HomeHost
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.feed.SubscriptionFeed
import org.cleanpipe.ui.theme.UiTheme
import org.schabi.newpipe.MainActivity
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.newui.uiTheme
import org.schabi.newpipe.util.NavigationHelper

/**
 * Plugs the app's feed, settings and screens into the new Home. This is the only place where Home
 * and the old code meet.
 */
class AppHomeHost(
    context: Context,
    override val videoActions: VideoActions,
    override val feed: SubscriptionFeed
) : HomeHost {
    private val app = context.applicationContext
    override val explore = AppExploreSource(app)
    private val prefs = PreferenceManager.getDefaultSharedPreferences(app)
    private val feedOnHomeKey = app.getString(R.string.show_subscriptions_on_home_key)

    override val theme: UiTheme
        get() = uiTheme(app)

    override fun feedOnHome(): Flow<Boolean> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { preferences, key ->
            if (key == feedOnHomeKey) trySend(preferences.getBoolean(feedOnHomeKey, false))
        }
        trySend(prefs.getBoolean(feedOnHomeKey, false))
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    override fun setFeedOnHome(enabled: Boolean) {
        prefs.edit { putBoolean(feedOnHomeKey, enabled) }
    }

    override fun openSearch(activity: Activity) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        NavigationHelper.openSearchFragment(fragmentActivity.supportFragmentManager, ServiceList.YouTube.serviceId, "")
    }

    override fun openChannel(activity: Activity, serviceId: Int, url: String, name: String) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        NavigationHelper.openChannelFragment(fragmentActivity.supportFragmentManager, serviceId, url, name)
    }

    override fun openExplore(activity: Activity) {
        (activity as? MainActivity)?.selectBottomTab(R.id.bottom_nav_explore)
    }

    override fun openSettings(activity: Activity) {
        NavigationHelper.openSettings(activity)
    }

    override fun openImport(activity: Activity) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        NavigationHelper.showScreen(fragmentActivity.supportFragmentManager, Subscriptions.importScreen())
    }
}
