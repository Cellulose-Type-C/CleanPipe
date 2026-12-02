package org.cleanpipe.desktop.hosts

import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.cleanpipe.desktop.data.DesktopChannelCountryResolver
import org.cleanpipe.desktop.data.DesktopCountryLocationManager
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.desktop.data.DesktopSettingsStore
import org.cleanpipe.desktop.data.DesktopSubscriptionFeed
import org.cleanpipe.desktop.data.toVideoItem
import org.cleanpipe.desktop.data.withDatabaseProgress
import org.cleanpipe.desktop.ui.DesktopNavigator
import org.cleanpipe.desktop.ui.DesktopRoute
import org.cleanpipe.desktop.ui.TopTab
import org.cleanpipe.home.ExploreCatalog
import org.cleanpipe.home.ExploreChannel
import org.cleanpipe.home.ExploreChannelGroup
import org.cleanpipe.home.ExploreChannelPage
import org.cleanpipe.home.ExploreKiosk
import org.cleanpipe.home.ExplorePage
import org.cleanpipe.home.ExploreSource
import org.cleanpipe.home.HomeAdaptiveSource
import org.cleanpipe.home.HomeHost
import org.cleanpipe.home.HomeplaysCache
import org.cleanpipe.home.HomeplaysPage
import org.cleanpipe.home.HomeplaysSettings
import org.cleanpipe.home.HomeplaysSource
import org.cleanpipe.home.cleanHomeplaysPhrase
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.CountryLocationController
import org.cleanpipe.ui.CountryLocationState
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.feed.SubscriptionFeed
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.videopage.data.Images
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

internal class DesktopHomeHost(
    override val context: PlatformContext,
    private val settings: DesktopSettingsStore,
    private val db: DesktopDatabase,
    override val videoActions: VideoActions,
    override val feed: SubscriptionFeed,
    private val navigator: DesktopNavigator,
    private val countryManager: DesktopCountryLocationManager,
    private val channelCountries: DesktopChannelCountryResolver
) : HomeHost {

    override val theme: UiTheme get() = settings.uiTheme
    override val country: CountryLocationController get() = countryManager
    override val explore: ExploreSource = DesktopExploreSource()
    override val homeplays: HomeplaysSource = DesktopHomeplaysSource()
    override val adaptive: HomeAdaptiveSource = DesktopAdaptiveSource()

    override fun homeplaysSettings(): Flow<HomeplaysSettings> = settings.homeplaysFlow()
    override fun saveHomeplays(settings: HomeplaysSettings) = this.settings.saveHomeplays(settings)
    override fun setHomeplaysEnabled(enabled: Boolean) = this.settings.setHomeplaysEnabled(enabled)
    override fun resetHomeplays() = this.settings.resetHomeplays()
    override fun homeplaysCache(): HomeplaysCache? = this.settings.loadHomeplaysCache()
    override fun saveHomeplaysCache(cache: HomeplaysCache) = this.settings.saveHomeplaysCache(cache)
    override fun dismissLegacyHomeplaysNotice() = this.settings.dismissLegacyNotice()

    override fun openSubscriptions(activity: PlatformActivity) = navigator.selectTab(TopTab.SUBSCRIPTIONS)
    override fun openSearch(activity: PlatformActivity) = navigator.push(DesktopRoute.Search(ServiceList.YouTube.serviceId))
    override fun openChannel(activity: PlatformActivity, serviceId: Int, url: String, name: String) =
        navigator.push(DesktopRoute.Channel(serviceId, url, name))
    override fun openExplore(activity: PlatformActivity) = navigator.selectTab(TopTab.EXPLORE)
    override fun openSettings(activity: PlatformActivity) = navigator.push(DesktopRoute.Settings)
    override fun openImport(activity: PlatformActivity) = navigator.push(DesktopRoute.ImportExport)

    private sealed interface NextCursor {
        val page: Page

        data class Kiosk(val extractorKioskId: String, override val page: Page) : NextCursor
        data class Search(val query: String, override val page: Page) : NextCursor
    }

    private inner class DesktopExploreSource : ExploreSource {
        private val service = ServiceList.YouTube
        private val nextPages = ConcurrentHashMap<String, NextCursor>()
        private val loadedCountryKeyByKiosk = ConcurrentHashMap<String, String>()

        override val kiosks: List<ExploreKiosk> = ExploreCatalog.kiosks

        override fun clearPagination() {
            nextPages.clear()
            loadedCountryKeyByKiosk.clear()
        }

        override fun prepareRefresh(kioskId: String) {
            nextPages.remove(kioskId)
            loadedCountryKeyByKiosk.remove(kioskId)
        }

        override suspend fun load(kioskId: String): ExplorePage = withContext(Dispatchers.IO) {
            val spec = ExploreCatalog.categoryFor(kioskId)
                ?: throw ContentNotAvailableException("Unknown explore category: $kioskId")
            val country = countryManager.countryState.value
            val requestKey = "${country.effectiveCode}|${country.matchLanguage}|${country.anonymousSearch}"

            val extId = spec.extractorKioskId ?: return@withContext loadSearchCategory(kioskId, spec, country, requestKey)

            val url = kioskUrl(extId)
            val info = try {
                KioskInfo.getInfo(service, url)
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnsupportedContentInCountryException) {
                return@withContext loadSearchFallbackPage(kioskId, spec, country, requestKey) ?: throw e
            } catch (e: ContentNotAvailableException) {
                return@withContext loadSearchFallbackPage(kioskId, spec, country, requestKey) ?: throw e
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
                val extra = runCatching { KioskInfo.getMoreItems(service, url, nextCursor.page) }.getOrNull()
                if (extra != null) {
                    combinedItems = (combinedItems + extra.items).distinctBy { it.url }
                    nextCursor = extra.nextPage?.takeIf(Page::isValid)?.let { NextCursor.Kiosk(extId, it) }
                    pageResult = page(kioskId, combinedItems, nextCursor, country)
                }
            }
            if (pageResult.page.videos.isEmpty() || needsCountrySupplement(country, pageResult)) {
                pageResult = supplementStreams(kioskId, spec, country, combinedItems, nextCursor) ?: pageResult
            }
            pageResult.page
        }

        override suspend fun loadMore(kioskId: String): ExplorePage = withContext(Dispatchers.IO) {
            var cursor = nextPages[kioskId] ?: return@withContext ExplorePage(emptyList(), hasMore = false)
            val country = countryManager.countryState.value
            val more = when (cursor) {
                is NextCursor.Kiosk -> KioskInfo.getMoreItems(service, kioskUrl(cursor.extractorKioskId), cursor.page)
                is NextCursor.Search -> SearchInfo.getMoreItems(service, searchHandler(cursor.query), cursor.page)
            }
            val nextCursor = more.nextPage?.takeIf(Page::isValid)?.let {
                when (cursor) {
                    is NextCursor.Kiosk -> cursor.copy(page = it)
                    is NextCursor.Search -> cursor.copy(page = it)
                }
            }
            var result = page(kioskId, more.items, nextCursor, country).page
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

        private fun kioskUrl(kioskId: String): String =
            service.kioskList.getListLinkHandlerFactoryByType(kioskId).fromId(kioskId).url

        private fun searchHandler(query: String) =
            service.searchQHFactory.fromQuery(query, listOf(CONTENT_FILTER_VIDEOS), "")

        private suspend fun loadSearchCategory(
            kioskId: String,
            spec: ExploreCatalog.CategorySpec,
            country: CountryLocationState,
            requestKey: String
        ): ExplorePage {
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

            return pageResult.page
        }

        private suspend fun loadSearchFallbackPage(
            kioskId: String,
            spec: ExploreCatalog.CategorySpec,
            country: CountryLocationState,
            requestKey: String
        ): ExplorePage? {
            val fallback = runCatching { loadSearchCategory(kioskId, spec, country, requestKey) }.getOrNull()
                ?: return null
            return if (fallback.videos.isEmpty() && fallback.filteredOutCount == 0) null else fallback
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
            val qualifiers = DesktopChannelCountryResolver.searchQualifiersFor(country.effectiveCode, country.displayName)
                .take(MAX_COUNTRY_SUPPLEMENTS)
            val scoped = qualifiers.map { "${base.first()} $it" }
            return if (spec.countryScopedSearch) {
                scoped + base
            } else {
                base + scoped
            }
        }

        private suspend fun page(
            kioskId: String,
            items: List<InfoItem>,
            next: NextCursor?,
            country: CountryLocationState
        ): FilteredExplorePage {
            val validNext = next?.takeIf { Page.isValid(it.page) }
            if (validNext == null) nextPages.remove(kioskId) else nextPages[kioskId] = validNext
            val videos = ExploreCatalog.filterVideos(
                kioskId,
                items.filterIsInstance<StreamInfoItem>()
                    .map { it.toVideoItem() }
                    .withDatabaseProgress(db)
            )
            val filtered = channelCountries.filterAndRankVideos(videos, country.effectiveCode, country.mode)
            return FilteredExplorePage(
                page = ExplorePage(
                    videos = filtered.items,
                    hasMore = validNext != null,
                    filteredOutCount = filtered.filteredOutCount
                ),
                verifiedCount = filtered.verifiedCount
            )
        }

        override suspend fun loadChannels(kioskId: String): List<ExploreChannelGroup> =
            loadChannelsPage(kioskId).groups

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

            val country = countryManager.countryState.value
            var groups = cleanRawGroups
            var filtered = filterChannelGroups(groups, country)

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
                    filtered = filterChannelGroups(groups, country)
                }
            }
            ExploreChannelPage(
                groups = filtered.items,
                filteredOutCount = filtered.filteredOutCount
            )
        }

        private suspend fun filterChannelGroups(
            groups: List<ExploreChannelGroup>,
            country: CountryLocationState
        ) = channelCountries.filterAndRankGroupedChannels(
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
            avatarUrl = Images.small(thumbnails),
            subscriberCount = subscriberCount,
            isVerified = isVerified
        )

        private fun needsCountrySupplement(country: CountryLocationState, result: FilteredExplorePage): Boolean =
            country.mode != CountryFilterMode.STANDARD &&
                (result.page.videos.size < MIN_LOCAL_EXPLORE_RESULTS || result.verifiedCount < MIN_LOCAL_EXPLORE_RESULTS)

        private suspend fun supplementStreams(
            kioskId: String,
            spec: ExploreCatalog.CategorySpec,
            country: CountryLocationState,
            existingItems: List<InfoItem>,
            nextCursor: NextCursor?
        ): FilteredExplorePage? {
            val queries = buildList {
                val topic = spec.searchQueries.firstOrNull()
                if (topic != null && country.mode != CountryFilterMode.STANDARD) {
                    val qualifiers = DesktopChannelCountryResolver.searchQualifiersFor(
                        country.effectiveCode,
                        country.displayName
                    )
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
                        return candidate
                    }
                }
            }
            return bestResult
        }

        private fun searchCleanChannels(
            country: CountryLocationState,
            existingGroups: List<ExploreChannelGroup>
        ): List<ExploreChannel> {
            val seenUrls = existingGroups.flatMap { it.channels }.mapTo(HashSet()) { it.url }
            val queries = buildList {
                if (country.mode != CountryFilterMode.STANDARD) {
                    val qualifiers = DesktopChannelCountryResolver.searchQualifiersFor(
                        country.effectiveCode,
                        country.displayName
                    )
                    for (qualifier in qualifiers.take(MAX_COUNTRY_SUPPLEMENTS)) {
                        add("podcast $qualifier")
                        add(qualifier)
                    }
                }
                addAll(ExploreCatalog.cleanChannelFallbackQueries)
            }.distinct()

            val collected = ArrayList<ExploreChannel>()
            for (query in queries) {
                val items = searchItems(query, CONTENT_FILTER_CHANNELS).filterIsInstance<ChannelInfoItem>()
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
    }

    private inner class DesktopHomeplaysSource : HomeplaysSource {
        private val service = ServiceList.YouTube
        private val nextPages = ConcurrentHashMap<String, Page>()

        override suspend fun load(query: String): HomeplaysPage = withContext(Dispatchers.IO) {
            val info = SearchInfo.getInfo(service, handler(query))
            val items = info.relatedItems.orEmpty()
            if (items.isEmpty()) {
                info.errors.firstOrNull { it !is SearchExtractor.NothingFoundException }?.let { throw it }
            }
            val basePage = page(query, items, info.nextPage)
            val country = countryManager.countryState.value
            if (country.mode != CountryFilterMode.STRICT_LOCAL ||
                basePage.videos.size >= MIN_STRICT_RESULTS_PER_QUERY ||
                query.contains(country.displayName, ignoreCase = true)
            ) {
                return@withContext basePage
            }

            val qualifiers = DesktopChannelCountryResolver.searchQualifiersFor(country.effectiveCode, country.displayName)
            if (qualifiers.any { query.contains(it, ignoreCase = true) }) {
                return@withContext basePage
            }
            val qualifier = qualifiers.firstOrNull() ?: country.displayName
            val extraInfo = runCatching { SearchInfo.getInfo(service, handler("$query $qualifier")) }.getOrNull()
            val extraItems = extraInfo?.relatedItems.orEmpty()
            if (extraItems.isEmpty()) return@withContext basePage

            val combinedItems = (items + extraItems).distinctBy { it.url }
            page(query, combinedItems, info.nextPage)
        }

        override suspend fun loadMore(query: String): HomeplaysPage = withContext(Dispatchers.IO) {
            val next = nextPages[query] ?: return@withContext HomeplaysPage(emptyList(), hasMore = false)
            val more = SearchInfo.getMoreItems(service, handler(query), next)
            if (more.items.isEmpty()) more.errors.firstOrNull()?.let { throw it }
            page(query, more.items, more.nextPage)
        }

        private fun handler(query: String) = service.searchQHFactory.fromQuery(query, emptyList(), "")

        private suspend fun page(query: String, items: List<InfoItem>, next: Page?): HomeplaysPage {
            val following = next?.takeIf(Page::isValid)
            if (following == null) nextPages.remove(query) else nextPages[query] = following
            val videos = items.filterIsInstance<StreamInfoItem>()
                .map { it.toVideoItem() }
                .withDatabaseProgress(db)
            val country = countryManager.countryState.value
            val filtered = channelCountries.filterAndRankVideos(videos, country.effectiveCode, country.mode)
            return HomeplaysPage(
                videos = filtered.items,
                hasMore = following != null,
                filteredOutCount = filtered.filteredOutCount
            )
        }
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
        const val MIN_STRICT_RESULTS_PER_QUERY = 4
        const val MAX_COUNTRY_SUPPLEMENTS = 2
    }

    private inner class DesktopAdaptiveSource : HomeAdaptiveSource {
        override suspend fun normallyWatchedQueries(): List<String> = withContext(Dispatchers.IO) {
            val current = settings.current
            if (!current.homeplays.enabled || !current.keepWatchHistory || !current.homeplays.adaptive) {
                return@withContext emptyList()
            }
            val signals = db.recentWatchSignals(limit = 80)
            if (signals.isEmpty()) return@withContext emptyList()

            val nowMs = System.currentTimeMillis()
            val scored = signals.mapNotNull { entry ->
                val channel = entry.uploaderName.trim()
                val title = entry.title.trim()
                if (channel.isEmpty() && title.isEmpty()) return@mapNotNull null

                val daysAgo = ((nowMs - entry.watchedAtMs).coerceAtLeast(0L)) / 86_400_000L
                val recencyMultiplier = when {
                    daysAgo <= 3 -> 3.0
                    daysAgo <= 7 -> 2.5
                    daysAgo <= 14 -> 2.0
                    daysAgo <= 30 -> 1.5
                    daysAgo <= 60 -> 1.2
                    else -> 1.0
                }
                val repeatMultiplier = 1.0 + (entry.watchCount.coerceAtLeast(1L) - 1L) * 0.4
                val durationMs = entry.durationSeconds * 1000L
                val completionMultiplier = if (durationMs > 0L && entry.progressMs != null) {
                    val fraction = entry.progressMs.toDouble() / durationMs
                    when {
                        fraction >= 0.7 -> 1.3
                        fraction >= 0.3 -> 1.0
                        fraction < 0.1 -> 0.5
                        else -> 0.8
                    }
                } else {
                    1.0
                }
                val score = recencyMultiplier * repeatMultiplier * completionMultiplier
                Triple(channel, title, score)
            }
            if (scored.isEmpty()) return@withContext emptyList()

            val channelScores = mutableMapOf<String, Double>()
            val channelCounts = mutableMapOf<String, Int>()
            for ((channel, _, score) in scored) {
                if (channel.isNotEmpty() && !channel.equals("Unknown", ignoreCase = true)) {
                    channelScores[channel] = (channelScores[channel] ?: 0.0) + score
                    channelCounts[channel] = (channelCounts[channel] ?: 0) + 1
                }
            }
            val rankedChannels = channelScores.entries
                .map { (ch, s) -> ch to (s * if ((channelCounts[ch] ?: 1) > 1) 1.2 else 1.0) }
                .sortedByDescending { it.second }
                .map { it.first }

            val topicQueries = scored.sortedByDescending { it.third }
                .take(30)
                .mapNotNull { (channel, title, _) -> extractAdaptiveTopic(title, channel) }
                .distinctBy { it.lowercase() }

            val interleaved = mutableListOf<String>()
            val channelIter = rankedChannels.iterator()
            val topicIter = topicQueries.iterator()
            while (channelIter.hasNext() || topicIter.hasNext()) {
                if (channelIter.hasNext()) interleaved.add(channelIter.next())
                if (channelIter.hasNext()) interleaved.add(channelIter.next())
                if (topicIter.hasNext()) interleaved.add(topicIter.next())
            }

            interleaved
                .map(::cleanHomeplaysPhrase)
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .take(12)
        }

        private fun extractAdaptiveTopic(title: String, channel: String): String? {
            var text = title
                .replace(Regex("\\[.*?\\]"), " ")
                .replace(Regex("\\(.*?\\)"), " ")
                .replace(Regex("[|•·/\\\\#_—–\\-~:!?\"',;]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (channel.isNotBlank()) {
                text = text.replace(channel, "", ignoreCase = true).trim()
            }
            val stopWords = setOf(
                "the", "and", "for", "with", "from", "into", "about", "after", "before", "that",
                "this", "these", "those", "your", "our", "their", "have", "has", "had", "was",
                "were", "are", "how", "what", "why", "when", "where", "who", "which", "video",
                "audio", "official", "music", "lyrics", "lyric", "full", "episode", "season",
                "part", "live", "stream", "trailer", "teaser", "remix", "highlights", "review",
                "reaction", "react", "first", "time", "watch", "watching", "shorts"
            )
            val words = text.split(" ").filter { w ->
                val lower = w.lowercase()
                lower.length in 3..25 && lower !in stopWords
            }
            if (words.isEmpty()) return null
            return words.take(4).joinToString(" ").takeIf { it.length >= 3 }
        }
    }
}
