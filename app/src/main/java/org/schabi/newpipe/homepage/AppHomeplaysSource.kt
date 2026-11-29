package org.schabi.newpipe.homepage

import android.content.Context
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.cleanpipe.home.HomeplaysPage
import org.cleanpipe.home.HomeplaysSource
import org.cleanpipe.ui.CountryFilterMode
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.search.SearchExtractor
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.localization.ChannelCountryResolver
import org.schabi.newpipe.localization.CountryLocationManager
import org.schabi.newpipe.newui.toVideoItem

/**
 * Runs the Homeplays searches through the extractor and ranks/filters results according to the
 * active content country and accuracy mode. Every query keeps its own continuation, so a short
 * feed can still be extended one query at a time. This is deliberately separate from Explore's
 * paging map: both screens may be open at once.
 */
class AppHomeplaysSource(context: Context) : HomeplaysSource {
    private val app = context.applicationContext
    private val service = ServiceList.YouTube
    private val nextPages = ConcurrentHashMap<String, Page>()

    override suspend fun load(query: String): HomeplaysPage = withContext(Dispatchers.IO) {
        val info = SearchInfo.getInfo(service, handler(query))
        val items = info.relatedItems.orEmpty()
        if (items.isEmpty()) {
            // The extractor reports "nothing found" as an error; only a real failure is thrown.
            info.errors.firstOrNull { it !is SearchExtractor.NothingFoundException }?.let { throw it }
        }
        val basePage = page(query, items, info.nextPage)
        val country = CountryLocationManager.getInstance(app).countryState.value
        if (country.mode != CountryFilterMode.STRICT_LOCAL ||
            basePage.videos.size >= MIN_STRICT_RESULTS_PER_QUERY ||
            query.contains(country.displayName, ignoreCase = true)
        ) {
            return@withContext basePage
        }

        // Plain English topic keywords often return mostly US/global channels even with gl set;
        // run supplemental country-qualified search when strict filtering leaves few items.
        val qualifiers = ChannelCountryResolver.searchQualifiersFor(country.effectiveCode, country.displayName)
        if (qualifiers.any { query.contains(it, ignoreCase = true) }) {
            return@withContext basePage
        }
        val qualifier = qualifiers.firstOrNull() ?: country.displayName
        val localizedQuery = "$query $qualifier"
        val extraInfo = runCatching { SearchInfo.getInfo(service, handler(localizedQuery)) }.getOrNull()
        val extraItems = extraInfo?.relatedItems.orEmpty()
        if (extraItems.isEmpty()) return@withContext basePage

        val combinedItems = (items + extraItems).distinctBy { it.url }
        page(query, combinedItems, info.nextPage)
    }

    override suspend fun loadMore(query: String): HomeplaysPage = withContext(Dispatchers.IO) {
        val next = nextPages[query] ?: return@withContext HomeplaysPage(emptyList(), false)
        val result = SearchInfo.getMoreItems(service, handler(query), next)
        if (result.items.isEmpty()) result.errors.firstOrNull()?.let { throw it }
        page(query, result.items, result.nextPage)
    }

    private fun handler(query: String) = service.searchQHFactory.fromQuery(query, emptyList(), "")

    private suspend fun page(query: String, items: List<InfoItem>, next: Page?): HomeplaysPage {
        val following = next?.takeIf(Page::isValid)
        if (following == null) nextPages.remove(query) else nextPages[query] = following
        val videos = items.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }
        val country = CountryLocationManager.getInstance(app).countryState.value
        val filtered = ChannelCountryResolver.getInstance(app)
            .filterAndRankVideos(videos, country.effectiveCode, country.mode)
        return HomeplaysPage(
            videos = filtered.items,
            hasMore = following != null,
            filteredOutCount = filtered.filteredOutCount
        )
    }

    private companion object {
        const val MIN_STRICT_RESULTS_PER_QUERY = 4
    }
}
