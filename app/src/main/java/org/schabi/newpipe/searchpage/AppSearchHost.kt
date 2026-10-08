package org.schabi.newpipe.searchpage

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.reactive.asFlow
import kotlinx.coroutines.rx3.await
import kotlinx.coroutines.rx3.awaitSingleOrNull
import kotlinx.coroutines.withContext
import org.cleanpipe.search.ChannelSubscriptions
import org.cleanpipe.search.SearchHistoryGateway
import org.cleanpipe.search.SearchHost
import org.cleanpipe.search.SearchPreferences
import org.cleanpipe.search.SearchTheme
import org.cleanpipe.videopage.VideoPage
import org.schabi.newpipe.R
import org.schabi.newpipe.database.subscription.SubscriptionEntity
import org.schabi.newpipe.error.ReCaptchaActivity
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.info_list.dialog.InfoItemDialog
import org.schabi.newpipe.local.history.HistoryRecordManager
import org.schabi.newpipe.local.subscription.SubscriptionManager
import org.schabi.newpipe.settings.NewPipeSettings
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.util.ThemeHelper
import org.schabi.newpipe.util.image.ImageStrategy
import org.schabi.newpipe.youtubeaccount.YoutubeAccounts
import org.schabi.newpipe.youtubeaccount.YoutubeLoginActivity

/**
 * Plugs the app's history, subscriptions and screens into the new search screen. This is the only
 * place where the search screen and the old code meet.
 */
class AppSearchHost(context: Context) : SearchHost {
    private val app = context.applicationContext

    override val preferences: SearchPreferences = Preferences(app)
    override val history: SearchHistoryGateway = History(app)
    override val subscriptions: ChannelSubscriptions = Subscriptions(app)

    override fun openVideo(context: Context, item: StreamInfoItem) {
        NavigationHelper.openVideoPage(context, item)
    }

    override fun prefetchVideo(item: StreamInfoItem) {
        VideoPage.prefetch(item.serviceId, item.url)
    }

    override fun openChannel(activity: Activity, serviceId: Int, url: String, name: String) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        NavigationHelper.openChannelFragment(fragmentActivity.supportFragmentManager, serviceId, url, name)
    }

    override fun openPlaylist(activity: Activity, serviceId: Int, url: String, name: String) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        NavigationHelper.openPlaylistFragment(fragmentActivity.supportFragmentManager, serviceId, url, name)
    }

    override fun showVideoMenu(fragment: Fragment, item: StreamInfoItem) {
        try {
            InfoItemDialog.Builder(fragment.activity, fragment.context, fragment, item).create().show()
        } catch (e: IllegalArgumentException) {
            InfoItemDialog.Builder.reportErrorDuringInitialization(e, item)
        }
    }

    override suspend fun linkIntent(context: Context, text: String): Intent? = withContext(Dispatchers.IO) {
        val service = runCatching { NewPipe.getServiceByUrl(text) }.getOrNull() ?: return@withContext null
        if (service.getLinkTypeByUrl(text) == StreamingService.LinkType.NONE) return@withContext null
        NavigationHelper.getIntentByLink(context, service, text)
    }

    override fun handleLoadError(activity: Activity, error: Throwable): Boolean {
        if (error is AgeRestrictedContentException) {
            return offerSignIn(activity)
        }
        if (error !is ReCaptchaException) return false
        Toast.makeText(activity, R.string.recaptcha_request_toast, Toast.LENGTH_LONG).show()
        activity.startActivity(
            Intent(activity, ReCaptchaActivity::class.java)
                .putExtra(ReCaptchaActivity.RECAPTCHA_URL_EXTRA, error.url)
        )
        return true
    }

    /**
     * YouTube only shows the results of some searches to signed in users. Offers to sign in, if
     * that can help: not if the user is signed in already, in which case it is the account which
     * is not allowed to see them.
     */
    private fun offerSignIn(activity: Activity): Boolean {
        if (YoutubeAccounts.manager.isSignedIn) return false
        AlertDialog.Builder(activity)
            .setTitle(R.string.youtube_account_age_title)
            .setMessage(R.string.youtube_account_age_message)
            .setPositiveButton(R.string.youtube_account_sign_in) { _, _ ->
                activity.startActivity(Intent(activity, YoutubeLoginActivity::class.java))
            }
            .setNegativeButton(R.string.youtube_account_not_now, null)
            .show()
        return true
    }

    private class Preferences(private val context: Context) : SearchPreferences {
        private val prefs = PreferenceManager.getDefaultSharedPreferences(context)

        override val theme: SearchTheme
            get() = when (ThemeHelper.getThemeForService(context, -1)) {
                R.style.LightTheme -> SearchTheme.LIGHT
                R.style.BlackTheme -> SearchTheme.BLACK
                else -> SearchTheme.DARK
            }

        override val showHistorySuggestions: Boolean
            get() = NewPipeSettings.showLocalSearchSuggestions(context, prefs)

        override val showRemoteSuggestions: Boolean
            get() = NewPipeSettings.showRemoteSearchSuggestions(context, prefs)
    }

    private class History(context: Context) : SearchHistoryGateway {
        private val manager by lazy { HistoryRecordManager(context) }

        override suspend fun matching(query: String, limit: Int): List<String> = manager.getRelatedSearches(query, limit, limit).firstOrError().await()

        override suspend fun record(serviceId: Int, query: String) {
            // Does nothing when the user keeps no search history.
            manager.onSearched(serviceId, query).awaitSingleOrNull()
        }

        override suspend fun remove(query: String) {
            manager.deleteSearchHistory(query).await()
        }

        override suspend fun clear() {
            manager.deleteCompleteSearchHistory().await()
        }

        override suspend fun watchProgress(items: List<StreamInfoItem>): Map<String, Float> {
            val states = manager.loadStreamStateBatch(items).await()
            return items.mapNotNull { item ->
                val state = states[HistoryRecordManager.streamStateKey(item)] ?: return@mapNotNull null
                if (item.duration <= 0) return@mapNotNull null
                val fraction = state.progressMillis / (item.duration * 1000f)
                fraction.takeIf { it > 0f }?.let { item.url to it.coerceAtMost(1f) }
            }.toMap()
        }
    }

    private class Subscriptions(context: Context) : ChannelSubscriptions {
        private val manager by lazy { SubscriptionManager(context) }

        override fun observe(serviceId: Int, channelUrl: String): Flow<Boolean> = manager.subscriptionTable().getSubscriptionFlowable(serviceId, channelUrl)
            .asFlow()
            .map { it.isNotEmpty() }
            .distinctUntilChanged()

        override suspend fun subscribe(item: ChannelInfoItem) {
            val entity = SubscriptionEntity().apply {
                serviceId = item.serviceId
                url = item.url
                name = item.name
                avatarUrl = ImageStrategy.imageListToDbUrl(item.thumbnails)
                subscriberCount = item.subscriberCount.takeIf { it >= 0 }
                description = item.description
            }
            withContext(Dispatchers.IO) { manager.insertSubscription(entity) }
        }

        override suspend fun unsubscribe(serviceId: Int, channelUrl: String) {
            withContext(Dispatchers.IO) { manager.subscriptionTable().deleteSubscription(serviceId, channelUrl) }
        }
    }
}
