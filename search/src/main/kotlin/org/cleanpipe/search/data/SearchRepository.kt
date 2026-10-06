package org.cleanpipe.search.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler
import org.schabi.newpipe.extractor.search.SearchExtractor
import org.schabi.newpipe.extractor.search.SearchInfo

/** One page of results. */
internal data class ResultsPage(val items: List<InfoItem>, val nextPage: Page?)

/** The first page of a search, plus what the service says about the query itself. */
internal data class SearchResult(
    val page: ResultsPage,
    /** A spelling the service suggests instead, or null. */
    val suggestion: String?,
    /** True when the service already searched for [suggestion] instead of the typed query. */
    val corrected: Boolean
)

/**
 * Runs searches and fetches suggestions through the extractor. This, together with
 * [ContentFilters], is the only place that knows the extractor's search API, so a different
 * extractor only has to be plugged in here.
 */
internal object SearchRepository {

    /**
     * Searches [query]. An empty result is a normal outcome (no exception); any other failure is
     * thrown.
     */
    suspend fun search(serviceId: Int, query: String, contentFilter: String?): SearchResult = withContext(Dispatchers.IO) {
        val service = NewPipe.getService(serviceId)
        val info = SearchInfo.getInfo(service, handler(serviceId, query, contentFilter))
        val items = info.relatedItems.orEmpty()
        if (items.isEmpty()) {
            // The extractor reports "nothing found" as an error; anything else is a real failure.
            info.errors.firstOrNull { it !is SearchExtractor.NothingFoundException }?.let { throw it }
        }
        SearchResult(
            page = ResultsPage(items, info.nextPage.takeIf(Page::isValid)),
            suggestion = info.searchSuggestion?.trim()?.takeIf { it.isNotEmpty() },
            corrected = info.isCorrectedSearch
        )
    }

    suspend fun more(serviceId: Int, query: String, contentFilter: String?, page: Page): ResultsPage = withContext(Dispatchers.IO) {
        val service = NewPipe.getService(serviceId)
        val result = SearchInfo.getMoreItems(service, handler(serviceId, query, contentFilter), page)
        if (result.items.isEmpty()) result.errors.firstOrNull()?.let { throw it }
        ResultsPage(result.items, result.nextPage.takeIf(Page::isValid))
    }

    /** What the service suggests for a partly typed [query]. */
    suspend fun suggestions(serviceId: Int, query: String): List<String> = withContext(Dispatchers.IO) {
        NewPipe.getService(serviceId).suggestionExtractor?.suggestionList(query).orEmpty()
    }

    private fun handler(serviceId: Int, query: String, contentFilter: String?): SearchQueryHandler =
        NewPipe.getService(serviceId).searchQHFactory.fromQuery(query, listOfNotNull(contentFilter), "")
}

/** The result types a service can filter by, as the extractor names them. */
internal object ContentFilters {
    /** The extractor's name for "no filter"; the screen uses null instead. */
    private const val ALL = "all"

    /** Prefix of YouTube Music's filters, which get a section of their own. */
    const val MUSIC_PREFIX = "music_"

    /** The filters [serviceId] offers, without "all", in the service's order. */
    fun available(serviceId: Int): List<String> = runCatching {
        NewPipe.getService(serviceId).searchQHFactory.availableContentFilter.filter { it != ALL }
    }.getOrDefault(emptyList())
}
