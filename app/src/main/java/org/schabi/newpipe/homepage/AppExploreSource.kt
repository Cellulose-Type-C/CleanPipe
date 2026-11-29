package org.schabi.newpipe.homepage

import android.content.Context
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.cleanpipe.home.ExploreChannel
import org.cleanpipe.home.ExploreChannelGroup
import org.cleanpipe.home.ExploreChannelPage
import org.cleanpipe.home.ExploreKiosk
import org.cleanpipe.home.ExploreKioskKind
import org.cleanpipe.home.ExplorePage
import org.cleanpipe.home.ExploreSource
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.CountryLocationState
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.UnsupportedContentInCountryException
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.localization.ChannelCountryResolver
import org.schabi.newpipe.localization.CountryLocationManager
import org.schabi.newpipe.newui.toVideoItem
import org.schabi.newpipe.util.ExtractorHelper
import org.schabi.newpipe.util.InfoCache
import org.schabi.newpipe.util.KioskTranslator
import org.schabi.newpipe.util.awaitOnIo
import org.schabi.newpipe.util.image.ImageStrategy

/**
 * Explore's lists are the kiosks the YouTube extractor offers, and the channels it suggests to
 * browse, which are not a kiosk as they are not videos. Applies the active content country and
 * location accuracy mode to both video kiosks and featured channels, clearing stale cached
 * kiosks and supplementing sparse or country-unsupported kiosks when needed.
 */
class AppExploreSource(context: Context) : ExploreSource {
    private val app = context.applicationContext
    private val service = ServiceList.YouTube

    /** The page which follows the last one given of each list, for the lists which have more. */
    private val nextPages = ConcurrentHashMap<String, Page>()
    private val loadedCountryKeyByKiosk = ConcurrentHashMap<String, String>()

    override val kiosks: List<ExploreKiosk> by lazy {
        val list = service.kioskList
        val default = list.defaultKioskId
        val videos = (listOf(default) + list.availableKiosks.filter { it != default })
            .map { ExploreKiosk(it, KioskTranslator.getTranslatedKioskName(it, app)) }
        videos + ExploreKiosk(CHANNELS_ID, KioskTranslator.getTranslatedKioskName(CHANNELS_ID, app), ExploreKioskKind.CHANNELS)
    }

    override fun clearPagination() {
        nextPages.clear()
        loadedCountryKeyByKiosk.clear()
        val cache = InfoCache.getInstance()
        for (kiosk in kiosks) {
            if (kiosk.kind != ExploreKioskKind.CHANNELS) {
                runCatching { kioskUrl(kiosk.id) }.getOrNull()?.let { url ->
                    cache.removeInfo(service.serviceId, url, InfoCache.Type.KIOSK)
                }
            }
        }
    }

    override suspend fun load(kioskId: String): ExplorePage {
        val country = CountryLocationManager.getInstance(app).countryState.value
        val requestKey = countryRequestKey(country)
        val forceLoad = loadedCountryKeyByKiosk[kioskId] != requestKey
        val url = kioskUrl(kioskId)

        val info = try {
            ExtractorHelper.getKioskInfo(service.serviceId, url, forceLoad).awaitOnIo()
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnsupportedContentInCountryException) {
            return countryFallbackPage(kioskId, country) ?: throw e
        } catch (e: ContentNotAvailableException) {
            return countryFallbackPage(kioskId, country) ?: throw e
        }
        loadedCountryKeyByKiosk[kioskId] = requestKey

        var combinedItems: List<InfoItem> = info.relatedItems
        var nextPage: Page? = info.nextPage
        var pageResult = page(kioskId, combinedItems, nextPage, country)

        if (needsCountrySupplement(country, pageResult) && nextPage != null) {
            val extra = withContext(Dispatchers.IO) {
                runCatching { KioskInfo.getMoreItems(service, url, nextPage) }.getOrNull()
            }
            if (extra != null) {
                combinedItems = (combinedItems + extra.items).distinctBy { it.url }
                nextPage = extra.nextPage
                pageResult = page(kioskId, combinedItems, nextPage, country)
            }
        }

        if (needsCountrySupplement(country, pageResult)) {
            pageResult = supplementStreamsForCountry(kioskId, country, combinedItems, nextPage) ?: pageResult
        }

        return pageResult.page
    }

    override suspend fun loadMore(kioskId: String): ExplorePage = withContext(Dispatchers.IO) {
        val next = nextPages[kioskId] ?: return@withContext ExplorePage(emptyList(), hasMore = false)
        val items = KioskInfo.getMoreItems(service, kioskUrl(kioskId), next)
        val country = CountryLocationManager.getInstance(app).countryState.value
        page(kioskId, items.items, items.nextPage, country).page
    }

    private fun kioskUrl(kioskId: String): String = service.kioskList.getListLinkHandlerFactoryByType(kioskId).fromId(kioskId).url

    /** Keeps the page which follows, so that [loadMore] gets it, and gives the videos of this one. */
    private suspend fun page(
        kioskId: String,
        items: List<InfoItem>,
        next: Page?,
        country: CountryLocationState
    ): FilteredExplorePage {
        val validNext = next?.takeIf(Page::isValid)
        if (validNext == null) {
            nextPages.remove(kioskId)
        } else {
            nextPages[kioskId] = validNext
        }
        val videos = items.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }
        val filtered = ChannelCountryResolver.getInstance(app)
            .filterAndRankVideos(videos, country.effectiveCode, country.mode)
        return FilteredExplorePage(
            page = ExplorePage(
                videos = filtered.items,
                hasMore = validNext != null,
                filteredOutCount = filtered.filteredOutCount
            ),
            verifiedCount = filtered.verifiedCount
        )
    }

    override suspend fun loadChannels(kioskId: String): List<ExploreChannelGroup> = loadChannelsPage(kioskId).groups

    override suspend fun loadChannelsPage(kioskId: String): ExploreChannelPage = withContext(Dispatchers.IO) {
        val extractor = service.browseChannelsExtractor
        extractor.fetchPage()
        val rawGroups = extractor.shelves.map { shelf ->
            ExploreChannelGroup(
                title = shelf.title(),
                channels = shelf.channels().map { it.toExploreChannel() }
            )
        }
        val country = CountryLocationManager.getInstance(app).countryState.value
        val resolver = ChannelCountryResolver.getInstance(app)
        var filtered = filterChannelGroups(resolver, rawGroups, country)
        if (country.mode != CountryFilterMode.STANDARD &&
            filtered.verifiedCount < MIN_LOCAL_EXPLORE_CHANNELS
        ) {
            val extraChannels = searchCountryChannels(country, rawGroups)
            if (extraChannels.isNotEmpty()) {
                val extraGroup = ExploreChannelGroup(
                    title = KioskTranslator.getTranslatedKioskName(kioskId, app),
                    channels = extraChannels
                )
                filtered = filterChannelGroups(resolver, rawGroups + extraGroup, country)
            }
        }
        ExploreChannelPage(
            groups = filtered.items,
            filteredOutCount = filtered.filteredOutCount
        )
    }

    private suspend fun filterChannelGroups(
        resolver: ChannelCountryResolver,
        groups: List<ExploreChannelGroup>,
        country: CountryLocationState
    ) = resolver.filterAndRankGroupedChannels(
        groups = groups,
        targetCountryCode = country.effectiveCode,
        mode = country.mode,
        channelsOf = { it.channels },
        channelUrlOf = { it.url },
        textOf = { it.name },
        rebuildGroup = { group, channels -> group.copy(channels = channels) }
    )

    private fun ChannelInfoItem.toExploreChannel() = ExploreChannel(
        serviceId = service.serviceId,
        url = url,
        name = name,
        avatarUrl = ImageStrategy.imageListToDbUrl(thumbnails),
        subscriberCount = subscriberCount,
        isVerified = isVerified
    )

    private suspend fun countryFallbackPage(
        kioskId: String,
        country: CountryLocationState
    ): ExplorePage? {
        val supplemented = supplementStreamsForCountry(kioskId, country, emptyList(), null) ?: return null
        return if (supplemented.page.videos.isEmpty() && supplemented.page.filteredOutCount == 0) {
            null
        } else {
            nextPages.remove(kioskId)
            supplemented.page
        }
    }

    private fun needsCountrySupplement(country: CountryLocationState, result: FilteredExplorePage): Boolean {
        return country.mode != CountryFilterMode.STANDARD &&
            (result.page.videos.size < MIN_LOCAL_EXPLORE_RESULTS || result.verifiedCount < MIN_LOCAL_EXPLORE_RESULTS)
    }

    private suspend fun supplementStreamsForCountry(
        kioskId: String,
        country: CountryLocationState,
        existingItems: List<InfoItem>,
        nextPage: Page?
    ): FilteredExplorePage? = withContext(Dispatchers.IO) {
        val topic = KIOSK_SEARCH_TOPICS[kioskId] ?: return@withContext null
        val qualifiers = ChannelCountryResolver.searchQualifiersFor(country.effectiveCode, country.displayName)
        var merged = existingItems
        var bestResult: FilteredExplorePage? = null
        for (qualifier in qualifiers.take(MAX_COUNTRY_SUPPLEMENTS)) {
            val extra = searchCountryItems("$topic $qualifier", CONTENT_FILTER_VIDEOS)
                .filterIsInstance<StreamInfoItem>()
            if (extra.isNotEmpty()) {
                merged = (merged + extra).distinctBy { it.url }
                val candidate = page(kioskId, merged, nextPage, country)
                bestResult = candidate
                if (!needsCountrySupplement(country, candidate)) {
                    return@withContext candidate
                }
            }
        }
        bestResult
    }

    private suspend fun searchCountryChannels(
        country: CountryLocationState,
        existingGroups: List<ExploreChannelGroup>
    ): List<ExploreChannel> {
        val seenUrls = existingGroups.flatMap { it.channels }.mapTo(HashSet()) { it.url }
        val qualifiers = ChannelCountryResolver.searchQualifiersFor(country.effectiveCode, country.displayName)
        val collected = ArrayList<ExploreChannel>()
        for (qualifier in qualifiers.take(MAX_COUNTRY_SUPPLEMENTS)) {
            val items = searchCountryItems(qualifier, CONTENT_FILTER_CHANNELS)
                .filterIsInstance<ChannelInfoItem>()
            for (item in items) {
                if (seenUrls.add(item.url)) {
                    collected.add(item.toExploreChannel())
                }
            }
            if (collected.size >= MIN_LOCAL_EXPLORE_CHANNELS * 2) break
        }
        return collected
    }

    private fun searchCountryItems(query: String, contentFilter: String): List<InfoItem> = try {
        val qh = service.searchQHFactory.fromQuery(query, listOf(contentFilter), "")
        SearchInfo.getInfo(service, qh).relatedItems.orEmpty()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    private fun countryRequestKey(country: CountryLocationState): String = "${country.effectiveCode}|${country.matchLanguage}|${country.anonymousSearch}"

    private data class FilteredExplorePage(
        val page: ExplorePage,
        val verifiedCount: Int
    )

    private companion object {
        const val CHANNELS_ID = "channels"
        const val CONTENT_FILTER_VIDEOS = "videos"
        const val CONTENT_FILTER_CHANNELS = "channels"
        const val MIN_LOCAL_EXPLORE_RESULTS = 5
        const val MIN_LOCAL_EXPLORE_CHANNELS = 4
        const val MAX_COUNTRY_SUPPLEMENTS = 2

        val KIOSK_SEARCH_TOPICS: Map<String, String> = mapOf(
            "hype" to "trending",
            "Trending" to "trending",
            "live" to "live",
            "shorts" to "shorts",
            "topic_news" to "news",
            "topic_sports" to "sports",
            "topic_fashion_and_beauty" to "fashion beauty",
            "trending_music" to "trending music",
            "trending_gaming" to "gaming",
            "trending_movies_and_shows" to "movie trailers",
            "trending_podcasts_episodes" to "podcast"
        )
    }
}
