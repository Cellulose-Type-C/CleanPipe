package org.cleanpipe.app.core.playback.queue

import org.cleanpipe.extractor.Page
import org.cleanpipe.extractor.playlist.PlaylistInfo
import org.cleanpipe.extractor.stream.StreamInfoItem

/** A remote playlist queue: the loaded page plus its continuation token. */
class PlaylistPlayQueue : AbstractInfoPlayQueue<PlaylistInfo> {
    constructor(info: PlaylistInfo) : super(info)

    constructor(info: PlaylistInfo, index: Int) : super(info, index)

    constructor(
        serviceId: Int,
        url: String?,
        nextPage: Page?,
        streams: List<StreamInfoItem>,
        index: Int
    ) : super(serviceId, url, nextPage, streams, index)

    constructor(
        serviceId: Int,
        url: String?,
        nextPage: Page?,
        streams: List<StreamInfoItem>,
        index: Int,
        name: String?
    ) : super(serviceId, url, nextPage, streams, index, name)
}
