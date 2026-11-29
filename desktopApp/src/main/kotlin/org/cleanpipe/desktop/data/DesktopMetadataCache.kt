package org.cleanpipe.desktop.data

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.StreamInfo

/** Shared extraction cache across screens, video page prefetching, and download setup. */
internal class DesktopMetadataCache {
    private data class Cached<T>(val value: T, val loadedAtMs: Long)

    private val streamCache = ConcurrentHashMap<String, Cached<StreamInfo>>()
    private val channelCache = ConcurrentHashMap<String, Cached<ChannelInfo>>()
    private val playlistCache = ConcurrentHashMap<String, Cached<PlaylistInfo>>()

    suspend fun getStreamInfo(serviceId: Int, url: String, forceRefresh: Boolean = false): StreamInfo =
        withContext(Dispatchers.IO) {
            val key = "$serviceId:$url"
            if (!forceRefresh) {
                streamCache[key]?.takeIf { System.currentTimeMillis() - it.loadedAtMs < TTL_MS }?.let { return@withContext it.value }
            }
            val loaded = StreamInfo.getInfo(NewPipe.getService(serviceId), url)
            streamCache[key] = Cached(loaded, System.currentTimeMillis())
            loaded
        }

    suspend fun getChannelInfo(serviceId: Int, url: String, forceRefresh: Boolean = false): ChannelInfo =
        withContext(Dispatchers.IO) {
            val key = "$serviceId:$url"
            if (!forceRefresh) {
                channelCache[key]?.takeIf { System.currentTimeMillis() - it.loadedAtMs < TTL_MS }?.let { return@withContext it.value }
            }
            val loaded = ChannelInfo.getInfo(NewPipe.getService(serviceId), url)
            channelCache[key] = Cached(loaded, System.currentTimeMillis())
            loaded
        }

    suspend fun getPlaylistInfo(serviceId: Int, url: String, forceRefresh: Boolean = false): PlaylistInfo =
        withContext(Dispatchers.IO) {
            val key = "$serviceId:$url"
            if (!forceRefresh) {
                playlistCache[key]?.takeIf { System.currentTimeMillis() - it.loadedAtMs < TTL_MS }?.let { return@withContext it.value }
            }
            val loaded = PlaylistInfo.getInfo(NewPipe.getService(serviceId), url)
            playlistCache[key] = Cached(loaded, System.currentTimeMillis())
            loaded
        }

    fun clearAll() {
        streamCache.clear()
        channelCache.clear()
        playlistCache.clear()
    }

    private companion object {
        const val TTL_MS = 20 * 60 * 1000L
    }
}
