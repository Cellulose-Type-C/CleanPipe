package org.cleanpipe.app.core.playback.queue

import org.cleanpipe.extractor.Page
import org.cleanpipe.extractor.channel.tabs.ChannelTabInfo
import org.cleanpipe.extractor.linkhandler.ListLinkHandler
import org.cleanpipe.extractor.stream.StreamInfoItem

/** A channel-tab queue: the loaded page plus the link handler needed for a continuation. */
class ChannelTabPlayQueue(
    serviceId: Int,
    internal val linkHandler: ListLinkHandler,
    nextPage: Page? = null,
    streams: List<StreamInfoItem> = emptyList(),
    index: Int = 0
) : AbstractInfoPlayQueue<ChannelTabInfo>(
    serviceId = serviceId,
    baseUrl = linkHandler.url,
    nextPage = nextPage,
    streams = streams,
    index = index
) {
    constructor(serviceId: Int, linkHandler: ListLinkHandler) : this(
        serviceId = serviceId,
        linkHandler = linkHandler,
        nextPage = null,
        streams = emptyList(),
        index = 0
    )
}
