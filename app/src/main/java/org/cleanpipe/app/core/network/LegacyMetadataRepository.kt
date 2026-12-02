package org.cleanpipe.app.core.network

import org.cleanpipe.app.util.ExtractorHelper
import org.cleanpipe.app.util.InfoCache
import org.cleanpipe.extractor.stream.StreamInfo

/** Coroutine adapter over the existing coalescing extractor and InfoCache implementation. */
class LegacyMetadataRepository : MetadataRepository {
    override suspend fun getStreamInfo(
        serviceId: Int,
        url: String,
        forceRefresh: Boolean
    ): StreamInfo = ExtractorHelper.getStreamInfo(serviceId, url, forceRefresh)

    override fun clear() {
        InfoCache.getInstance().clearCache()
    }

    override fun trim() {
        InfoCache.getInstance().trimCache()
    }
}
