package org.cleanpipe.app.core.playback.queue

import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.StreamInfoItem

class SinglePlayQueue : PlayQueue {
    constructor(item: StreamInfoItem) : super(0, listOf(PlayQueueItem(item)))

    constructor(info: StreamInfo) : super(0, listOf(PlayQueueItem(info)))

    constructor(item: PlayQueueItem) : super(0, listOf(item))

    constructor(info: StreamInfo, startPosition: Long) : super(0, listOf(PlayQueueItem(info))) {
        getItem()?.recoveryPosition = startPosition
    }

    constructor(items: List<StreamInfoItem>, index: Int) : super(index, items.map(::PlayQueueItem))

    override fun isComplete(): Boolean = true
}
