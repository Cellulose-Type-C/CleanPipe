package org.cleanpipe.app.searchpage

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.cleanpipe.app.R
import org.cleanpipe.app.core.navigation.appNavigator
import org.cleanpipe.app.database.subscription.SubscriptionEntity
import org.cleanpipe.app.error.ReCaptchaActivity
import org.cleanpipe.app.local.history.HistoryRecordManager
import org.cleanpipe.app.local.subscription.SubscriptionManager
import org.cleanpipe.app.localization.ChannelCountryResolver
import org.cleanpipe.app.localization.CountryLocationManager
import org.cleanpipe.app.newui.AppVideoActions
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.app.settings.NewPipeSettings
import org.cleanpipe.app.util.ThemeHelper
import org.cleanpipe.app.util.image.ImageStrategy
import org.cleanpipe.app.youtubeaccount.YoutubeAccounts
import org.cleanpipe.app.youtubeaccount.YoutubeLoginActivity
import org.cleanpipe.extractor.InfoItem
import org.cleanpipe.extractor.NewPipe
import org.cleanpipe.extractor.StreamingService
import org.cleanpipe.extractor.channel.ChannelInfoItem
import org.cleanpipe.extractor.exceptions.AgeRestrictedContentException
import org.cleanpipe.extractor.exceptions.ReCaptchaException
import org.cleanpipe.extractor.search.SearchInfo
import org.cleanpipe.extractor.stream.StreamInfoItem
import org.cleanpipe.search.ChannelSubscriptions
import org.cleanpipe.search.SearchHistoryGateway
import org.cleanpipe.search.SearchHost
import org.cleanpipe.search.SearchPreferences
import org.cleanpipe.search.SearchTheme
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.CountryFilterResult
import org.cleanpipe.ui.CountryLocationController
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.components.showInfoBoxDialog
import org.cleanpipe.videopage.VideoPage

/**
 * Plugs the app's history, subscriptions and screens into the new search screen. This is the only
 * place where the search screen and the old code meet.
 */
class AppSearchHost(context: Context) : SearchHost {
    private val app = context.applicationContext

    override val preferences: SearchPreferences = Preferences(app)
    override val history: SearchHistoryGateway = History(app)
    override val subscriptions: ChannelSubscriptions = Subscriptions(app)
    override val country: CountryLocationController = CountryLocationManager.getInstance(app)
    override val videoActions: VideoActions = AppVideoActions(app)

    override suspend fun filterResultsForCountry(
        serviceId: Int,
        query: String,
        contentFilter: String?,
        items: List<InfoItem>
    ): CountryFilterResult<InfoItem> = withContext(Dispatchers.IO) {
        val state = country.countryState.value
        if (state.mode == CountryFilterMode.STANDARD) {
            return@withContext CountryFilterResult(items)
        }
        val resolver = ChannelCountryResolver.getInstance(app)
        val initial = resolver.filterAndRankSearchItems(items, state.effectiveCode, state.mode)
        val needsSupplement = initial.items.size < MIN_LOCAL_SEARCH_RESULTS ||
            initial.verifiedCount < MIN_LOCAL_SEARCH_RESULTS
        if (!needsSupplement) {
            return@withContext initial
        }

        val qualifiers = ChannelCountryResolver.searchQualifiersFor(state.effectiveCode, state.displayName)
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty() || qualifiers.any { trimmedQuery.contains(it, ignoreCase = true) }) {
            return@withContext initial
        }

        val service = runCatching { NewPipe.getService(serviceId) }.getOrNull() ?: return@withContext initial
        var merged = items
        for (qualifier in qualifiers.take(MAX_COUNTRY_SUPPLEMENTS)) {
            val qualifiedQuery = "$trimmedQuery $qualifier"
            val extra = try {
                val qh = service.searchQHFactory.fromQuery(qualifiedQuery, listOfNotNull(contentFilter), "")
                SearchInfo.getInfo(service, qh).relatedItems.orEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            if (extra.isNotEmpty()) {
                merged = (merged + extra).distinctBy { "${it.infoType}:${it.url}" }
                val check = resolver.filterAndRankSearchItems(merged, state.effectiveCode, state.mode)
                if (check.items.size >= MIN_LOCAL_SEARCH_RESULTS && check.verifiedCount >= MIN_LOCAL_SEARCH_RESULTS) {
                    return@withContext check
                }
            }
        }
        if (merged === items) initial else resolver.filterAndRankSearchItems(merged, state.effectiveCode, state.mode)
    }

    override suspend fun filterResultsForCountry(items: List<InfoItem>): CountryFilterResult<InfoItem> {
        val state = country.countryState.value
        return ChannelCountryResolver.getInstance(app)
            .filterAndRankSearchItems(items, state.effectiveCode, state.mode)
    }

    override fun openVideo(context: Context, item: StreamInfoItem) {
        VideoPage.open(context, org.cleanpipe.videopage.VideoRequest.of(item, -1))
    }

    override fun prefetchVideo(item: StreamInfoItem) {
        VideoPage.prefetch(item.serviceId, item.url)
    }

    override fun openChannel(activity: Activity, serviceId: Int, url: String, name: String) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        fragmentActivity.appNavigator().openChannel(fragmentActivity, serviceId, url, name)
    }

    override fun openPlaylist(activity: Activity, serviceId: Int, url: String, name: String) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        fragmentActivity.appNavigator().openPlaylist(fragmentActivity, serviceId, url, name)
    }

    override suspend fun linkIntent(context: Context, text: String): Intent? = withContext(Dispatchers.IO) {
        val service = runCatching { NewPipe.getServiceByUrl(text) }.getOrNull() ?: return@withContext null
        if (service.getLinkTypeByUrl(text) == StreamingService.LinkType.NONE) return@withContext null
        org.cleanpipe.app.util.NavigationHelper.getIntentByLink(context, service, text)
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
        showInfoBoxDialog(
            context = activity,
            theme = uiTheme(activity),
            title = activity.getString(R.string.youtube_account_age_title),
            message = activity.getString(R.string.youtube_account_age_message),
            primaryLabel = activity.getString(R.string.youtube_account_sign_in),
            onPrimary = {
                activity.startActivity(Intent(activity, YoutubeLoginActivity::class.java))
            },
            doodle = InfoboxDoodle.SIGN_IN,
            secondaryLabel = activity.getString(R.string.youtube_account_not_now)
        )
        return true
    }

    private class Preferences(private val context: Context) : SearchPreferences {
        private val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        private val showSearchAsYoutubeKey = context.getString(R.string.show_search_as_youtube_key)
        private val _showSearchAsYoutube = MutableStateFlow(prefs.getBoolean(showSearchAsYoutubeKey, false))
        private val listener = SharedPreferences.OnSharedPreferenceChangeListener { sharedPreferences, key ->
            if (key == showSearchAsYoutubeKey || key == null) {
                _showSearchAsYoutube.value = sharedPreferences.getBoolean(showSearchAsYoutubeKey, false)
            }
        }

        init {
            prefs.registerOnSharedPreferenceChangeListener(listener)
        }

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

        override val showSearchAsYoutube: StateFlow<Boolean>
            get() = _showSearchAsYoutube
    }

    private class History(context: Context) : SearchHistoryGateway {
        private val manager by lazy { HistoryRecordManager(context) }

        override suspend fun matching(query: String, limit: Int): List<String> = manager.getRelatedSearches(query, limit, limit).first()

        override suspend fun record(serviceId: Int, query: String) {
            // Does nothing when the user keeps no search history.
            manager.onSearched(serviceId, query)
        }

        override suspend fun remove(query: String) {
            manager.deleteSearchHistory(query)
        }

        override suspend fun clear() {
            manager.deleteCompleteSearchHistory()
        }

        override suspend fun watchProgress(items: List<StreamInfoItem>): Map<String, Float> {
            val states = manager.loadStreamStateBatch(items)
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

        override fun observe(serviceId: Int, channelUrl: String): Flow<Boolean> = manager.subscriptionTable().getSubscriptionFlow(serviceId, channelUrl)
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

    private companion object {
        const val MIN_LOCAL_SEARCH_RESULTS = 5
        const val MAX_COUNTRY_SUPPLEMENTS = 2
    }
}
