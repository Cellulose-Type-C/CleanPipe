package org.cleanpipe.app.homepage

import android.app.Activity
import android.content.Context
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.Flow
import org.cleanpipe.app.core.navigation.AppTab
import org.cleanpipe.app.core.navigation.appNavigator
import org.cleanpipe.app.localization.CountryLocationManager
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.extractor.ServiceList
import org.cleanpipe.home.HomeHost
import org.cleanpipe.home.HomeplaysCache
import org.cleanpipe.home.HomeplaysSettings
import org.cleanpipe.subscriptions.Subscriptions
import org.cleanpipe.ui.CountryLocationController
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.feed.SubscriptionFeed
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.theme.UiTheme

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
    override val context: PlatformContext get() = app
    private val homeplaysStore = HomeplaysStore(app)
    override val explore = AppExploreSource(app)
    override val homeplays = AppHomeplaysSource(app)
    override val adaptive = AppHomeAdaptiveSource(app)
    override val country: CountryLocationController = CountryLocationManager.getInstance(app)

    override val theme: UiTheme
        get() = uiTheme(app)

    override fun homeplaysSettings(): Flow<HomeplaysSettings> = homeplaysStore.settingsFlow()

    override fun saveHomeplays(settings: HomeplaysSettings) = homeplaysStore.save(settings)

    override fun setHomeplaysEnabled(enabled: Boolean) = homeplaysStore.setEnabled(enabled)

    override fun resetHomeplays() = homeplaysStore.reset()

    override fun homeplaysCache(): HomeplaysCache? = homeplaysStore.cache()

    override fun saveHomeplaysCache(cache: HomeplaysCache) = homeplaysStore.saveCache(cache)

    override fun dismissLegacyHomeplaysNotice() = homeplaysStore.dismissLegacyNotice()

    override fun openSubscriptions(activity: Activity) {
        (activity as? FragmentActivity)?.appNavigator()?.selectTab(activity as FragmentActivity, AppTab.SUBSCRIPTIONS)
    }

    override fun openSearch(activity: Activity) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        fragmentActivity.appNavigator().openSearch(fragmentActivity, ServiceList.YouTube.serviceId)
    }

    override fun openChannel(activity: Activity, serviceId: Int, url: String, name: String) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        fragmentActivity.appNavigator().openChannel(fragmentActivity, serviceId, url, name)
    }

    override fun openExplore(activity: Activity) {
        (activity as? FragmentActivity)?.appNavigator()?.selectTab(activity as FragmentActivity, AppTab.EXPLORE)
    }

    override fun openSettings(activity: Activity) {
        activity.startActivity(android.content.Intent(activity, org.cleanpipe.app.settings.SettingsActivity::class.java))
    }

    override fun openImport(activity: Activity) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        fragmentActivity.appNavigator().showScreen(fragmentActivity, Subscriptions.importScreen())
    }
}
