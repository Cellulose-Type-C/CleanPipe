package org.cleanpipe.videopage.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.job
import org.cleanpipe.videopage.VideoPage
import org.schabi.newpipe.extractor.stream.StreamInfo

/**
 * Loads [StreamInfo]. Requests for the same video share one network call, so a prefetch started
 * from a list tap is picked up by the page instead of being repeated. Results are kept for a while
 * because stream links expire after a few hours.
 */
internal object StreamRepository {
    private const val MAX_ENTRIES = 30
    private const val MAX_AGE_MS = 30 * 60 * 1000L

    private data class Key(val serviceId: Int, val url: String)
    private class Entry(val info: StreamInfo, val loadedAt: Long)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val inFlight = HashMap<Key, Deferred<StreamInfo>>()
    private val cache = object : LinkedHashMap<Key, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Entry>) = size > MAX_ENTRIES
    }

    /** Bumped by [clear]; a load that started before it must not fill the emptied cache again. */
    private var generation = 0

    /**
     * Forgets the results and the loads in progress. The links of a stream only work from the
     * address that asked for them, so after a change of network the links which were kept would be
     * refused, and the page would have to load again when playback fails.
     */
    fun clear() = synchronized(lock) {
        generation++
        cache.clear()
        inFlight.clear()
    }

    /** A fresh cached result, if there is one. Never touches the network. */
    fun cached(serviceId: Int, url: String): StreamInfo? = synchronized(lock) {
        cache[Key(serviceId, url)]
            ?.takeIf { monotonicMs() - it.loadedAt < MAX_AGE_MS }
            ?.info
    }

    fun prefetch(serviceId: Int, url: String) {
        if (cached(serviceId, url) == null) start(Key(serviceId, url))
    }

    suspend fun load(serviceId: Int, url: String, forceRefresh: Boolean = false): StreamInfo {
        if (!forceRefresh) cached(serviceId, url)?.let { return it }
        return start(Key(serviceId, url), forceRefresh).await()
    }

    private fun start(key: Key, forceRefresh: Boolean = false): Deferred<StreamInfo> = synchronized(lock) {
        inFlight[key]?.takeUnless { forceRefresh }?.let { return it }
        val gen = generation
        val deferred = scope.async {
            val self = coroutineContext.job
            try {
                // Through the host, so what the app fetched elsewhere is reused instead of
                // being fetched again, and what is fetched here serves the rest of the app too.
                VideoPage.host.loadStreamInfoAsync(key.serviceId, key.url, forceRefresh).also { info ->
                    // The load spans the network change that cleared everything: its result is
                    // from the old address, so it is handed to the caller but never cached.
                    synchronized(lock) { if (gen == generation) cache[key] = Entry(info, monotonicMs()) }
                }
            } finally {
                // A forced refresh may have replaced this request in the meantime.
                synchronized(lock) { if (inFlight[key] === self) inFlight.remove(key) }
            }
        }
        inFlight[key] = deferred
        deferred
    }

    private fun monotonicMs(): Long = System.nanoTime() / 1_000_000L
}
