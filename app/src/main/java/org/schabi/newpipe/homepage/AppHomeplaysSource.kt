package org.schabi.newpipe.homepage

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.cleanpipe.home.HomeplaysPage
import org.cleanpipe.home.HomeplaysSource
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.search.SearchExtractor
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.newui.toVideoItem

/**
 * Runs the Homeplays searches through the extractor. Every query keeps its own continuation, so a
 * short feed can still be extended one query at a time. This is deliberately separate from
 * Explore's paging map: both screens may be open at once.
 */
class AppHomeplaysSource : HomeplaysSource {
    private val service = ServiceList.YouTube
    private val nextPages = ConcurrentHashMap<String, Page>()

    override suspend fun load(query: String): HomeplaysPage = withContext(Dispatchers.IO) {
        val info = SearchInfo.getInfo(service, handler(query))
        val items = info.relatedItems.orEmpty()
        if (items.isEmpty()) {
            // The extractor reports "nothing found" as an error; only a real failure is thrown.
            info.errors.firstOrNull { it !is SearchExtractor.NothingFoundException }?.let { throw it }
        }
        page(query, items, info.nextPage)
    }

    override suspend fun loadMore(query: String): HomeplaysPage = withContext(Dispatchers.IO) {
        val next = nextPages[query] ?: return@withContext HomeplaysPage(emptyList(), false)
        val result = SearchInfo.getMoreItems(service, handler(query), next)
        if (result.items.isEmpty()) result.errors.firstOrNull()?.let { throw it }
        page(query, result.items, result.nextPage)
    }

    private fun handler(query: String) = service.searchQHFactory.fromQuery(query, emptyList(), "")

    private fun page(query: String, items: List<InfoItem>, next: Page?): HomeplaysPage {
        val following = next?.takeIf(Page::isValid)
        if (following == null) nextPages.remove(query) else nextPages[query] = following
        return HomeplaysPage(
            videos = items.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() },
            hasMore = following != null
        )
    }
}
