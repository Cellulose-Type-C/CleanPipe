package org.cleanpipe.app.homepage

import android.content.Context
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.cleanpipe.app.localization.ChannelCountryResolver
import org.cleanpipe.app.localization.CountryLocationManager
import org.cleanpipe.app.newui.toVideoItem
import org.cleanpipe.app.util.ExtractorHelper
import org.cleanpipe.app.util.InfoCache
import org.cleanpipe.app.util.awaitOnIo
import org.cleanpipe.app.util.image.ImageStrategy
import org.cleanpipe.extractor.InfoItem
import org.cleanpipe.extractor.Page
import org.cleanpipe.extractor.ServiceList
import org.cleanpipe.extractor.channel.ChannelInfoItem
import org.cleanpipe.extractor.exceptions.ContentNotAvailableException
import org.cleanpipe.extractor.exceptions.UnsupportedContentInCountryException
import org.cleanpipe.extractor.kiosk.KioskInfo
import org.cleanpipe.extractor.search.SearchExtractor
import org.cleanpipe.extractor.search.SearchInfo
import org.cleanpipe.extractor.stream.StreamInfoItem
import org.cleanpipe.home.ExploreCatalog
import org.cleanpipe.home.ExploreChannel
import org.cleanpipe.home.ExploreChannelGroup
import org.cleanpipe.home.ExploreChannelPage
import org.cleanpipe.home.ExploreKiosk
import org.cleanpipe.home.ExplorePage
import org.cleanpipe.home.ExploreSource
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.CountryLocationState

/**
 * Explore provides curated, SFW discovery categories (Podcasts, News, Travel, Lofi & Focus,
 * Documentaries, and clean Channels) backed by YouTube kiosks and clean search queries rather than
 * distraction-heavy Hype/Shorts/Gaming feeds. Applies the active content country and location
 * accuracy mode, SFW/Shorts filtering via [ExploreCatalog], and pagination across both kiosks
 * and search-backed categories.
 */
class AppExploreSource(context: Context) : ExploreSource {
    private val app = context.applicationContext
    private val service = ServiceList.YouTube

    /** Pagination cursor for the next page of each loaded category. */
    private val nextPages = ConcurrentHashMap<String, NextCursor>()
    private val loadedCountryKeyByKiosk = ConcurrentHashMap<String, String>()

    override val kiosks: List<ExploreKiosk> = ExploreCatalog.kiosks

    override fun clearPagination() {
        nextPages.clear()
        loadedCountryKeyByKiosk.clear()
        val cache = InfoCache.getInstance()
        for (spec in ExploreCatalog.categories) {
            val extId = spec.extractorKioskId ?: continue
            runCatching { kioskUrl(extId) }.getOrNull()?.let { url ->
                cache.removeInfo(service.serviceId, url, InfoCache.Type.KIOSK)
            }
        }
    }

    override fun prepareRefresh(kioskId: String) {
        nextPages.remove(kioskId)
        loadedCountryKeyByKiosk.remove(kioskId)
        ExploreCatalog.categoryFor(kioskId)?.extractorKioskId?.let { extId ->
            runCatching { kioskUrl(extId) }.getOrNull()?.let { url ->
                InfoCache.getInstance().removeInfo(service.serviceId, url, InfoCache.Type.KIOSK)
            }
        }
    }

    override suspend fun load(kioskId: String): ExplorePage {
        val spec = ExploreCatalog.categoryFor(kioskId)
            ?: throw ContentNotAvailableException("Unknown explore category: $kioskId")
        val country = CountryLocationManager.getInstance(app).countryState.value
        val requestKey = countryRequestKey(country)

        val extId = spec.extractorKioskId ?: return loadSearchCategory(kioskId, spec, country, requestKey)

        val forceLoad = loadedCountryKeyByKiosk[kioskId] != requestKey
        val url = kioskUrl(extId)

        val info = try {
            ExtractorHelper.getKioskInfo(service.serviceId, url, forceLoad).awaitOnIo()
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnsupportedContentInCountryException) {
            return loadSearchFallbackPage(kioskId, spec, country, requestKey) ?: throw e
        } catch (e: ContentNotAvailableException) {
            return loadSearchFallbackPage(kioskId, spec, country, requestKey) ?: throw e
        }
        loadedCountryKeyByKiosk[kioskId] = requestKey

        var combinedItems: List<InfoItem> = info.relatedItems
        var nextCursor: NextCursor? = info.nextPage?.takeIf(Page::isValid)?.let {
            NextCursor.Kiosk(extId, it)
        }
        var pageResult = page(kioskId, combinedItems, nextCursor, country)

        if ((pageResult.page.videos.size < MIN_CATEGORY_RESULTS || needsCountrySupplement(country, pageResult)) &&
            nextCursor is NextCursor.Kiosk
        ) {
            val extra = withContext(Dispatchers.IO) {
                runCatching { KioskInfo.getMoreItems(service, url, nextCursor.page) }.getOrNull()
            }
            if (extra != null) {
                combinedItems = (combinedItems + extra.items).distinctBy { it.url }
                nextCursor = extra.nextPage?.takeIf(Page::isValid)?.let { NextCursor.Kiosk(extId, it) }
                pageResult = page(kioskId, combinedItems, nextCursor, country)
            }
        }

        if (pageResult.page.videos.isEmpty() || needsCountrySupplement(country, pageResult)) {
            pageResult = supplementStreams(kioskId, spec, country, combinedItems, nextCursor) ?: pageResult
        }

        return pageResult.page
    }

    override suspend fun loadMore(kioskId: String): ExplorePage = withContext(Dispatchers.IO) {
        var cursor = nextPages[kioskId] ?: return@withContext ExplorePage(emptyList(), hasMore = false)
        val country = CountryLocationManager.getInstance(app).countryState.value
        val itemsPage = when (cursor) {
            is NextCursor.Kiosk -> KioskInfo.getMoreItems(service, kioskUrl(cursor.extractorKioskId), cursor.page)
            is NextCursor.Search -> SearchInfo.getMoreItems(service, searchHandler(cursor.query), cursor.page)
        }
        val nextCursor = itemsPage.nextPage?.takeIf(Page::isValid)?.let {
            when (cursor) {
                is NextCursor.Kiosk -> cursor.copy(page = it)
                is NextCursor.Search -> cursor.copy(page = it)
            }
        }
        var result = page(kioskId, itemsPage.items, nextCursor, country).page
        if (result.videos.isEmpty() && nextCursor != null) {
            cursor = nextCursor
            val followUp = when (cursor) {
                is NextCursor.Kiosk -> runCatching {
                    KioskInfo.getMoreItems(service, kioskUrl(cursor.extractorKioskId), cursor.page)
                }.getOrNull()

                is NextCursor.Search -> runCatching {
                    SearchInfo.getMoreItems(service, searchHandler(cursor.query), cursor.page)
                }.getOrNull()
            }
            if (followUp != null) {
                val followCursor = followUp.nextPage?.takeIf(Page::isValid)?.let {
                    when (cursor) {
                        is NextCursor.Kiosk -> cursor.copy(page = it)
                        is NextCursor.Search -> cursor.copy(page = it)
                    }
                }
                result = page(kioskId, followUp.items, followCursor, country).page
            }
        }
        result
    }

    private fun kioskUrl(kioskId: String): String = service.kioskList.getListLinkHandlerFactoryByType(kioskId).fromId(kioskId).url

    private fun searchHandler(query: String) = service.searchQHFactory.fromQuery(query, listOf(CONTENT_FILTER_VIDEOS), "")

    private suspend fun loadSearchCategory(
        kioskId: String,
        spec: ExploreCatalog.CategorySpec,
        country: CountryLocationState,
        requestKey: String
    ): ExplorePage = withContext(Dispatchers.IO) {
        val queries = candidateQueries(spec, country)
        val primaryQuery = queries.firstOrNull()
            ?: throw ContentNotAvailableException("No queries for category: $kioskId")

        val info = SearchInfo.getInfo(service, searchHandler(primaryQuery))
        var combinedItems: List<InfoItem> = info.relatedItems.orEmpty()
        if (combinedItems.isEmpty()) {
            info.errors.firstOrNull { it !is SearchExtractor.NothingFoundException }?.let { throw it }
        }
        loadedCountryKeyByKiosk[kioskId] = requestKey

        var nextCursor: NextCursor? = info.nextPage?.takeIf(Page::isValid)?.let {
            NextCursor.Search(primaryQuery, it)
        }
        var pageResult = page(kioskId, combinedItems, nextCursor, country)

        for (query in queries.drop(1)) {
            if (pageResult.page.videos.size >= MIN_CATEGORY_RESULTS && !needsCountrySupplement(country, pageResult)) {
                break
            }
            val extraInfo = runCatching { SearchInfo.getInfo(service, searchHandler(query)) }.getOrNull() ?: continue
            val extraItems = extraInfo.relatedItems.orEmpty().filterIsInstance<StreamInfoItem>()
            if (extraItems.isNotEmpty()) {
                combinedItems = (combinedItems + extraItems).distinctBy { it.url }
                if (nextCursor == null) {
                    nextCursor = extraInfo.nextPage?.takeIf(Page::isValid)?.let { NextCursor.Search(query, it) }
                }
                pageResult = page(kioskId, combinedItems, nextCursor, country)
            }
        }

        pageResult.page
    }

    private suspend fun loadSearchFallbackPage(
        kioskId: String,
        spec: ExploreCatalog.CategorySpec,
        country: CountryLocationState,
        requestKey: String
    ): ExplorePage? {
        val fallback = runCatching { loadSearchCategory(kioskId, spec, country, requestKey) }.getOrNull()
            ?: return null
        return if (fallback.videos.isEmpty() && fallback.filteredOutCount == 0) {
            null
        } else {
            fallback
        }
    }

    private fun candidateQueries(
        spec: ExploreCatalog.CategorySpec,
        country: CountryLocationState
    ): List<String> {
        val base = spec.searchQueries
        if (base.isEmpty()) return emptyList()
        val useCountryScope = country.mode != CountryFilterMode.STANDARD &&
            (spec.countryScopedSearch || country.mode == CountryFilterMode.STRICT_LOCAL)
        if (!useCountryScope) {
            return base
        }
        val qualifiers = ChannelCountryResolver.searchQualifiersFor(country.effectiveCode, country.displayName)
            .take(MAX_COUNTRY_SUPPLEMENTS)
        val scoped = qualifiers.map { "${base.first()} $it" }
        return if (spec.countryScopedSearch) {
            scoped + base
        } else {
            // Keep Lofi global first unless strict-local filtering leaves too few results
            base + scoped
        }
    }

    /** Keeps the cursor which follows, so that [loadMore] gets it, and filters/ranks the current page. */
    private suspend fun page(
        kioskId: String,
        items: List<InfoItem>,
        next: NextCursor?,
        country: CountryLocationState
    ): FilteredExplorePage {
        val validNext = next?.takeIf { Page.isValid(it.page) }
        if (validNext == null) {
            nextPages.remove(kioskId)
        } else {
            nextPages[kioskId] = validNext
        }
        val videos = ExploreCatalog.filterVideos(
            kioskId,
            items.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }
        )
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
        val cleanRawGroups = runCatching {
            val extractor = service.browseChannelsExtractor
            extractor.fetchPage()
            extractor.shelves
                .filter { ExploreCatalog.isCleanChannelShelf(it.title()) }
                .map { shelf ->
                    ExploreChannelGroup(
                        title = shelf.title(),
                        channels = shelf.channels().map { it.toExploreChannel() }
                    )
                }
                .filter { it.channels.isNotEmpty() }
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            emptyList()
        }

        val country = CountryLocationManager.getInstance(app).countryState.value
        val resolver = ChannelCountryResolver.getInstance(app)
        var groups = cleanRawGroups
        var filtered = filterChannelGroups(resolver, groups, country)

        val totalChannels = groups.sumOf { it.channels.size }
        val needsLocalChannels = country.mode != CountryFilterMode.STANDARD &&
            filtered.verifiedCount < MIN_LOCAL_EXPLORE_CHANNELS
        if (totalChannels < MIN_LOCAL_EXPLORE_CHANNELS || needsLocalChannels) {
            val extraChannels = searchCleanChannels(country, groups)
            if (extraChannels.isNotEmpty()) {
                val extraGroup = ExploreChannelGroup(
                    title = country.displayName.takeIf { needsLocalChannels && it.isNotBlank() }
                        ?: DEFAULT_CHANNEL_GROUP_TITLE,
                    channels = extraChannels
                )
                groups = groups + extraGroup
                filtered = filterChannelGroups(resolver, groups, country)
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

    private fun needsCountrySupplement(country: CountryLocationState, result: FilteredExplorePage): Boolean {
        return country.mode != CountryFilterMode.STANDARD &&
            (result.page.videos.size < MIN_LOCAL_EXPLORE_RESULTS || result.verifiedCount < MIN_LOCAL_EXPLORE_RESULTS)
    }

    private suspend fun supplementStreams(
        kioskId: String,
        spec: ExploreCatalog.CategorySpec,
        country: CountryLocationState,
        existingItems: List<InfoItem>,
        nextCursor: NextCursor?
    ): FilteredExplorePage? = withContext(Dispatchers.IO) {
        val queries = buildList {
            val topic = spec.searchQueries.firstOrNull()
            if (topic != null && country.mode != CountryFilterMode.STANDARD) {
                val qualifiers = ChannelCountryResolver.searchQualifiersFor(country.effectiveCode, country.displayName)
                for (qualifier in qualifiers.take(MAX_COUNTRY_SUPPLEMENTS)) {
                    add("$topic $qualifier")
                }
            }
            addAll(spec.searchQueries)
        }.distinct()

        var merged = existingItems
        var bestResult: FilteredExplorePage? = null
        for (query in queries) {
            val extra = searchItems(query, CONTENT_FILTER_VIDEOS)
                .filterIsInstance<StreamInfoItem>()
            if (extra.isNotEmpty()) {
                merged = (merged + extra).distinctBy { it.url }
                val candidate = page(kioskId, merged, nextCursor, country)
                bestResult = candidate
                if (candidate.page.videos.size >= MIN_CATEGORY_RESULTS && !needsCountrySupplement(country, candidate)) {
                    return@withContext candidate
                }
            }
        }
        bestResult
    }

    private fun searchCleanChannels(
        country: CountryLocationState,
        existingGroups: List<ExploreChannelGroup>
    ): List<ExploreChannel> {
        val seenUrls = existingGroups.flatMap { it.channels }.mapTo(HashSet()) { it.url }
        val queries = buildList {
            if (country.mode != CountryFilterMode.STANDARD) {
                val qualifiers = ChannelCountryResolver.searchQualifiersFor(country.effectiveCode, country.displayName)
                for (qualifier in qualifiers.take(MAX_COUNTRY_SUPPLEMENTS)) {
                    add("podcast $qualifier")
                    add(qualifier)
                }
            }
            addAll(ExploreCatalog.cleanChannelFallbackQueries)
        }.distinct()

        val collected = ArrayList<ExploreChannel>()
        for (query in queries) {
            val items = searchItems(query, CONTENT_FILTER_CHANNELS)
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

    private fun searchItems(query: String, contentFilter: String): List<InfoItem> = try {
        val qh = service.searchQHFactory.fromQuery(query, listOf(contentFilter), "")
        SearchInfo.getInfo(service, qh).relatedItems.orEmpty()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    private fun countryRequestKey(country: CountryLocationState): String = "${country.effectiveCode}|${country.matchLanguage}|${country.anonymousSearch}"

    private sealed interface NextCursor {
        val page: Page

        data class Kiosk(val extractorKioskId: String, override val page: Page) : NextCursor
        data class Search(val query: String, override val page: Page) : NextCursor
    }

    private data class FilteredExplorePage(
        val page: ExplorePage,
        val verifiedCount: Int
    )

    private companion object {
        const val CONTENT_FILTER_VIDEOS = "videos"
        const val CONTENT_FILTER_CHANNELS = "channels"
        const val DEFAULT_CHANNEL_GROUP_TITLE = "Podcasts & Documentary"
        const val MIN_CATEGORY_RESULTS = 4
        const val MIN_LOCAL_EXPLORE_RESULTS = 5
        const val MIN_LOCAL_EXPLORE_CHANNELS = 4
        const val MAX_COUNTRY_SUPPLEMENTS = 2
    }
}
