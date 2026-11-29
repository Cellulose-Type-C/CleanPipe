package org.schabi.newpipe.core.network

import org.schabi.newpipe.extractor.stream.StreamInfo

/** Shared boundary for stream metadata; playback recovery must bypass cached data. */
interface MetadataRepository {
    suspend fun getStreamInfo(serviceId: Int, url: String, forceRefresh: Boolean): StreamInfo
    fun clear()
    fun trim()
}
