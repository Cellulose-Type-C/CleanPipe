package org.cleanpipe.app.core.playback.queue

import org.cleanpipe.extractor.InfoItem
import org.cleanpipe.extractor.ListInfo
import org.cleanpipe.extractor.Page
import org.cleanpipe.extractor.stream.StreamInfoItem

/**
 * A loaded first page of a remote list plus its continuation token.
 *
 * The modern Media3 queue is bounded to the items that were loaded when playback started. The
 * token is retained for sharing/session compatibility and future coroutine-based pagination;
 * this class deliberately owns no network observers or Rx subscriptions.
 */
abstract class AbstractInfoPlayQueue<T : ListInfo<out InfoItem>> protected constructor(
    internal val serviceId: Int,
    internal val baseUrl: String?,
    internal var nextPage: Page?,
    streams: List<StreamInfoItem>,
    index: Int,
    name: String? = null
) : PlayQueue(index, extractListItems(streams)) {
    internal var isInitial: Boolean = streams.isEmpty()
    private val complete: Boolean = !isInitial && !Page.isValid(nextPage)

    init {
        this.name = name
    }

    protected constructor(info: T, index: Int = 0) : this(
        serviceId = info.serviceId,
        baseUrl = info.url,
        nextPage = info.nextPage,
        streams = info.relatedItems.filterIsInstance<StreamInfoItem>(),
        index = index,
        name = info.name
    )

    override fun isComplete(): Boolean = complete

    companion object {
        private fun extractListItems(infoItems: List<StreamInfoItem>): List<PlayQueueItem> {
            return infoItems.map(::PlayQueueItem)
        }
    }
}
