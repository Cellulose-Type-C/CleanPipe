package org.cleanpipe.desktop.hosts

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.cleanpipe.desktop.account.DesktopYoutubeAccountManager
import org.cleanpipe.desktop.data.DesktopChannelCountryResolver
import org.cleanpipe.desktop.data.DesktopCountryLocationManager
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.desktop.data.DesktopSettingsStore
import org.cleanpipe.desktop.ui.DesktopNavigator
import org.cleanpipe.desktop.ui.DesktopRoute
import org.cleanpipe.search.ChannelSubscriptions
import org.cleanpipe.search.SearchHistoryGateway
import org.cleanpipe.search.SearchHost
import org.cleanpipe.search.SearchPreferences
import org.cleanpipe.search.SearchTheme
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.CountryFilterResult
import org.cleanpipe.ui.CountryLocationController
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.platform.PlatformIntent
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.VideoRequest
import org.cleanpipe.videopage.data.Images
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

internal class DesktopSearchHost(
    private val settings: DesktopSettingsStore,
    private val db: DesktopDatabase,
    private val accounts: DesktopYoutubeAccountManager,
    override val videoActions: VideoActions,
    private val navigator: DesktopNavigator,
    private val countryManager: DesktopCountryLocationManager,
    private val channelCountries: DesktopChannelCountryResolver
) : SearchHost {

    override val country: CountryLocationController get() = countryManager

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
        val initial = channelCountries.filterAndRankSearchItems(items, state.effectiveCode, state.mode)
        val needsSupplement = initial.items.size < MIN_LOCAL_SEARCH_RESULTS ||
            initial.verifiedCount < MIN_LOCAL_SEARCH_RESULTS
        if (!needsSupplement) return@withContext initial

        val qualifiers = DesktopChannelCountryResolver.searchQualifiersFor(state.effectiveCode, state.displayName)
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty() || qualifiers.any { trimmedQuery.contains(it, ignoreCase = true) }) {
            return@withContext initial
        }

        val service = runCatching { NewPipe.getService(serviceId) }.getOrNull() ?: return@withContext initial
        var merged = items
        for (qualifier in qualifiers.take(MAX_COUNTRY_SUPPLEMENTS)) {
            val extra = try {
                val qh = service.searchQHFactory.fromQuery("$trimmedQuery $qualifier", listOfNotNull(contentFilter), "")
                SearchInfo.getInfo(service, qh).relatedItems.orEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            if (extra.isNotEmpty()) {
                merged = (merged + extra).distinctBy { "${it.infoType}:${it.url}" }
                val check = channelCountries.filterAndRankSearchItems(merged, state.effectiveCode, state.mode)
                if (check.items.size >= MIN_LOCAL_SEARCH_RESULTS && check.verifiedCount >= MIN_LOCAL_SEARCH_RESULTS) {
                    return@withContext check
                }
            }
        }
        if (merged === items) initial else channelCountries.filterAndRankSearchItems(merged, state.effectiveCode, state.mode)
    }

    override suspend fun filterResultsForCountry(items: List<InfoItem>): CountryFilterResult<InfoItem> {
        val state = country.countryState.value
        return channelCountries.filterAndRankSearchItems(items, state.effectiveCode, state.mode)
    }

    override val preferences: SearchPreferences = object : SearchPreferences {
        override val theme: SearchTheme get() = settings.searchTheme
        override val showHistorySuggestions: Boolean get() = settings.current.keepSearchHistory
        override val showRemoteSuggestions: Boolean get() = settings.current.showRemoteSuggestions
    }

    override val history: SearchHistoryGateway = object : SearchHistoryGateway {
        override suspend fun matching(query: String, limit: Int): List<String> = withContext(Dispatchers.IO) {
            if (!settings.current.keepSearchHistory) emptyList() else db.matchingSearches(query, limit)
        }

        override suspend fun record(serviceId: Int, query: String) = withContext(Dispatchers.IO) {
            if (settings.current.keepSearchHistory) db.recordSearch(serviceId, query)
        }

        override suspend fun remove(query: String): Unit = withContext(Dispatchers.IO) {
            db.removeSearch(query)
        }

        override suspend fun clear(): Unit = withContext(Dispatchers.IO) {
            db.clearSearches()
        }

        override suspend fun watchProgress(items: List<StreamInfoItem>): Map<String, Float> = withContext(Dispatchers.IO) {
            db.progressMap(items.map { it.serviceId to it.url })
        }
    }

    override val subscriptions: ChannelSubscriptions = object : ChannelSubscriptions {
        override fun observe(serviceId: Int, channelUrl: String): Flow<Boolean> =
            db.observeSubscription(serviceId, channelUrl).map { it != null }

        override suspend fun subscribe(item: ChannelInfoItem) = withContext(Dispatchers.IO) {
            db.upsertSubscription(
                serviceId = item.serviceId,
                url = item.url,
                name = item.name,
                avatarUrl = Images.small(item.thumbnails),
                subscriberCount = item.subscriberCount,
                description = item.description.orEmpty()
            )
            Unit
        }

        override suspend fun unsubscribe(serviceId: Int, channelUrl: String) = withContext(Dispatchers.IO) {
            db.unsubscribe(serviceId, channelUrl)
        }
    }

    override fun openVideo(context: PlatformContext, item: StreamInfoItem) {
        VideoPage.open(context, VideoRequest.of(item))
    }

    override fun prefetchVideo(item: StreamInfoItem) {
        VideoPage.prefetch(item.serviceId, item.url)
    }

    override fun openChannel(activity: PlatformActivity, serviceId: Int, url: String, name: String) {
        navigator.push(DesktopRoute.Channel(serviceId, url, name))
    }

    override fun openPlaylist(activity: PlatformActivity, serviceId: Int, url: String, name: String) {
        navigator.push(DesktopRoute.RemotePlaylist(serviceId, url, name))
    }

    override suspend fun linkIntent(context: PlatformContext, text: String): PlatformIntent? = withContext(Dispatchers.IO) {
        val service = runCatching { NewPipe.getServiceByUrl(text) }.getOrNull() ?: return@withContext null
        val type = service.getLinkTypeByUrl(text)
        if (type == StreamingService.LinkType.NONE) return@withContext null
        PlatformIntent(action = type.name, url = text, extras = mapOf("serviceId" to service.serviceId.toString()))
    }

    override fun openLinkIntent(activity: PlatformActivity, intent: PlatformIntent) {
        val url = intent.url ?: return
        val serviceId = intent.extras["serviceId"]?.toIntOrNull() ?: return
        when (intent.action) {
            StreamingService.LinkType.STREAM.name -> VideoPage.open(PlatformContext.Default, VideoRequest(serviceId, url))
            StreamingService.LinkType.CHANNEL.name -> navigator.push(DesktopRoute.Channel(serviceId, url, url))
            StreamingService.LinkType.PLAYLIST.name -> navigator.push(DesktopRoute.RemotePlaylist(serviceId, url, url))
        }
    }

    override fun handleLoadError(activity: PlatformActivity, error: Throwable): Boolean {
        if (error is AgeRestrictedContentException && !accounts.isSignedIn) {
            navigator.showSignInDialog = true
            return true
        }
        return false
    }

    private companion object {
        const val MIN_LOCAL_SEARCH_RESULTS = 5
        const val MAX_COUNTRY_SUPPLEMENTS = 2
    }
}
