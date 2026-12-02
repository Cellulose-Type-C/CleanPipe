package org.cleanpipe.app.util

import android.util.Log
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.app.MainActivity
import org.cleanpipe.extractor.Info
import org.cleanpipe.extractor.InfoItem
import org.cleanpipe.extractor.ListExtractor.InfoItemsPage
import org.cleanpipe.extractor.NewPipe
import org.cleanpipe.extractor.Page
import org.cleanpipe.extractor.channel.ChannelInfo
import org.cleanpipe.extractor.channel.tabs.ChannelTabInfo
import org.cleanpipe.extractor.comments.CommentsInfo
import org.cleanpipe.extractor.comments.CommentsInfoItem
import org.cleanpipe.extractor.kiosk.KioskInfo
import org.cleanpipe.extractor.linkhandler.ListLinkHandler
import org.cleanpipe.extractor.playlist.PlaylistInfo
import org.cleanpipe.extractor.search.SearchInfo
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.StreamInfoItem

object ExtractorHelper {
    private const val TAG = "ExtractorHelper"
    private val CACHE = InfoCache.getInstance()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Network loads currently being shared by callers. The entry is removed once the deferred
     * completes, so this map never becomes another cache.
     */
    private val IN_FLIGHT_LOADS = ConcurrentHashMap<String, Deferred<Info>>()

    private fun checkServiceId(serviceId: Int) {
        require(serviceId != NO_SERVICE_ID) { "serviceId is NO_SERVICE_ID" }
    }

    suspend fun searchFor(
        serviceId: Int,
        searchString: String,
        contentFilter: List<String>,
        sortFilter: String
    ): SearchInfo = withContext(Dispatchers.IO) {
        checkServiceId(serviceId)
        val service = NewPipe.getService(serviceId)
        SearchInfo.getInfo(
            service,
            service.searchQHFactory.fromQuery(searchString, contentFilter, sortFilter)
        )
    }

    suspend fun getMoreSearchItems(
        serviceId: Int,
        searchString: String,
        contentFilter: List<String>,
        sortFilter: String,
        page: Page?
    ): InfoItemsPage<InfoItem> = withContext(Dispatchers.IO) {
        checkServiceId(serviceId)
        val service = NewPipe.getService(serviceId)
        SearchInfo.getMoreItems(
            service,
            service.searchQHFactory.fromQuery(searchString, contentFilter, sortFilter),
            page
        )
    }

    suspend fun suggestionsFor(serviceId: Int, query: String): List<String> = withContext(Dispatchers.IO) {
        checkServiceId(serviceId)
        val extractor = NewPipe.getService(serviceId).suggestionExtractor
        extractor?.suggestionList(query) ?: emptyList()
    }

    suspend fun getStreamInfo(
        serviceId: Int,
        url: String,
        forceLoad: Boolean
    ): StreamInfo {
        checkServiceId(serviceId)
        return checkCache(forceLoad, serviceId, url, InfoCache.Type.STREAM) {
            StreamInfo.getInfo(NewPipe.getService(serviceId), url)
        }
    }

    suspend fun getChannelInfo(
        serviceId: Int,
        url: String,
        forceLoad: Boolean
    ): ChannelInfo {
        checkServiceId(serviceId)
        return checkCache(forceLoad, serviceId, url, InfoCache.Type.CHANNEL) {
            ChannelInfo.getInfo(NewPipe.getService(serviceId), url)
        }
    }

    suspend fun getChannelTab(
        serviceId: Int,
        listLinkHandler: ListLinkHandler,
        forceLoad: Boolean
    ): ChannelTabInfo {
        checkServiceId(serviceId)
        return checkCache(forceLoad, serviceId, listLinkHandler.url, InfoCache.Type.CHANNEL_TAB) {
            ChannelTabInfo.getInfo(NewPipe.getService(serviceId), listLinkHandler)
        }
    }

    suspend fun getMoreChannelTabItems(
        serviceId: Int,
        listLinkHandler: ListLinkHandler,
        nextPage: Page
    ): InfoItemsPage<InfoItem> = withContext(Dispatchers.IO) {
        checkServiceId(serviceId)
        ChannelTabInfo.getMoreItems(NewPipe.getService(serviceId), listLinkHandler, nextPage)
    }

    suspend fun getCommentsInfo(
        serviceId: Int,
        url: String,
        forceLoad: Boolean
    ): CommentsInfo {
        checkServiceId(serviceId)
        return checkCache(forceLoad, serviceId, url, InfoCache.Type.COMMENTS) {
            CommentsInfo.getInfo(NewPipe.getService(serviceId), url)
        }
    }

    suspend fun getMoreCommentItems(
        serviceId: Int,
        info: CommentsInfo,
        nextPage: Page?
    ): InfoItemsPage<CommentsInfoItem> = withContext(Dispatchers.IO) {
        checkServiceId(serviceId)
        CommentsInfo.getMoreItems(NewPipe.getService(serviceId), info, nextPage)
    }

    suspend fun getMoreCommentItems(
        serviceId: Int,
        url: String,
        nextPage: Page?
    ): InfoItemsPage<CommentsInfoItem> = withContext(Dispatchers.IO) {
        checkServiceId(serviceId)
        CommentsInfo.getMoreItems(NewPipe.getService(serviceId), url, nextPage)
    }

    suspend fun getPlaylistInfo(
        serviceId: Int,
        url: String,
        forceLoad: Boolean
    ): PlaylistInfo {
        checkServiceId(serviceId)
        return checkCache(forceLoad, serviceId, url, InfoCache.Type.PLAYLIST) {
            PlaylistInfo.getInfo(NewPipe.getService(serviceId), url)
        }
    }

    suspend fun getMorePlaylistItems(
        serviceId: Int,
        url: String,
        nextPage: Page
    ): InfoItemsPage<StreamInfoItem> = withContext(Dispatchers.IO) {
        checkServiceId(serviceId)
        PlaylistInfo.getMoreItems(NewPipe.getService(serviceId), url, nextPage)
    }

    suspend fun getKioskInfo(
        serviceId: Int,
        url: String,
        forceLoad: Boolean
    ): KioskInfo = checkCache(forceLoad, serviceId, url, InfoCache.Type.KIOSK) {
        KioskInfo.getInfo(NewPipe.getService(serviceId), url)
    }

    suspend fun getMoreKioskItems(
        serviceId: Int,
        url: String,
        nextPage: Page
    ): InfoItemsPage<StreamInfoItem> = withContext(Dispatchers.IO) {
        KioskInfo.getMoreItems(NewPipe.getService(serviceId), url, nextPage)
    }

    @JvmStatic
    fun getStreamInfoFuture(serviceId: Int, url: String, forceLoad: Boolean): CompletableFuture<StreamInfo> = runFuture { getStreamInfo(serviceId, url, forceLoad) }

    @JvmStatic
    fun getChannelInfoFuture(serviceId: Int, url: String, forceLoad: Boolean): CompletableFuture<ChannelInfo> = runFuture { getChannelInfo(serviceId, url, forceLoad) }

    @JvmStatic
    fun getChannelTabFuture(
        serviceId: Int,
        listLinkHandler: ListLinkHandler,
        forceLoad: Boolean
    ): CompletableFuture<ChannelTabInfo> = runFuture { getChannelTab(serviceId, listLinkHandler, forceLoad) }

    @JvmStatic
    fun getPlaylistInfoFuture(serviceId: Int, url: String, forceLoad: Boolean): CompletableFuture<PlaylistInfo> = runFuture { getPlaylistInfo(serviceId, url, forceLoad) }

    private fun <T> runFuture(block: suspend () -> T): CompletableFuture<T> {
        val future = CompletableFuture<T>()
        scope.launch {
            try {
                future.complete(block())
            } catch (t: Throwable) {
                future.completeExceptionally(t)
            }
        }
        return future
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <I : Info> checkCache(
        forceLoad: Boolean,
        serviceId: Int,
        url: String,
        cacheType: InfoCache.Type,
        loadFromNetwork: suspend () -> I
    ): I {
        checkServiceId(serviceId)
        if (forceLoad) {
            CACHE.removeInfo(serviceId, url, cacheType)
        } else {
            val cached = loadFromCache<I>(serviceId, url, cacheType)
            if (cached != null) return cached
        }

        val key = inFlightKey(serviceId, url, cacheType, forceLoad)
        val existing = IN_FLIGHT_LOADS[key]
        if (existing != null) {
            return existing.await() as I
        }

        val created = scope.async {
            val info = loadFromNetwork()
            CACHE.putInfo(serviceId, url, info, cacheType)
            info
        }
        created.invokeOnCompletion { IN_FLIGHT_LOADS.remove(key, created) }

        val winner = IN_FLIGHT_LOADS.putIfAbsent(key, created)
        if (winner != null) {
            created.cancel()
            return winner.await() as I
        }
        return created.await()
    }

    private fun inFlightKey(
        serviceId: Int,
        url: String,
        cacheType: InfoCache.Type,
        forceLoad: Boolean
    ): String = "$serviceId:${cacheType.ordinal}:$forceLoad:$url"

    @Suppress("UNCHECKED_CAST")
    private fun <I : Info> loadFromCache(
        serviceId: Int,
        url: String,
        cacheType: InfoCache.Type
    ): I? {
        checkServiceId(serviceId)
        val info = CACHE.getFromKey(serviceId, url, cacheType) as? I
        if (MainActivity.DEBUG) {
            Log.d(TAG, "loadFromCache() called, info > $info")
        }
        return info
    }

    @JvmStatic
    fun isCached(serviceId: Int, url: String, cacheType: InfoCache.Type): Boolean = loadFromCache<Info>(serviceId, url, cacheType) != null
}
