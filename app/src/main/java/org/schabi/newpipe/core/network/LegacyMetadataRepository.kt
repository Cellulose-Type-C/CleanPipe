package org.schabi.newpipe.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.util.ExtractorHelper
import org.schabi.newpipe.util.InfoCache

/** Coroutine adapter over the existing coalescing extractor and InfoCache implementation. */
class LegacyMetadataRepository : MetadataRepository {
    override suspend fun getStreamInfo(
        serviceId: Int,
        url: String,
        forceRefresh: Boolean
    ): StreamInfo = withContext(Dispatchers.IO) {
        ExtractorHelper.getStreamInfo(serviceId, url, forceRefresh).blockingGet()
    }

    override fun clear() {
        InfoCache.getInstance().clearCache()
    }

    override fun trim() {
        InfoCache.getInstance().trimCache()
    }
}
