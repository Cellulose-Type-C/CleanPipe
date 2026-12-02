package org.cleanpipe.app.core.playback.queue

import java.io.Serializable
import java.util.concurrent.CompletableFuture
import org.cleanpipe.app.util.ExtractorHelper
import org.cleanpipe.extractor.Image
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.StreamInfoItem
import org.cleanpipe.extractor.stream.StreamType

class PlayQueueItem private constructor(
    name: String?,
    url: String?,
    val serviceId: Int,
    val duration: Long,
    val thumbnails: List<Image>,
    uploader: String?,
    val uploaderUrl: String?,
    val streamType: StreamType
) : Serializable {
    val title: String = name ?: EMPTY_STRING
    val url: String = url ?: EMPTY_STRING
    val uploader: String = uploader ?: EMPTY_STRING

    private var autoQueued: Boolean = false
    val isAutoQueued: Boolean
        get() = autoQueued
    var recoveryPosition: Long = RECOVERY_UNSET
        internal set
    var error: Throwable? = null
        private set

    fun setAutoQueued(autoQueued: Boolean) {
        this.autoQueued = autoQueued
    }

    constructor(info: StreamInfo) : this(
        name = info.name,
        url = info.url,
        serviceId = info.serviceId,
        duration = info.duration,
        thumbnails = info.thumbnails,
        uploader = info.uploaderName,
        uploaderUrl = info.uploaderUrl,
        streamType = info.streamType
    ) {
        if (info.startPosition > 0) {
            recoveryPosition = info.startPosition * 1000
        }
    }

    internal constructor(item: StreamInfoItem) : this(
        name = item.name,
        url = item.url,
        serviceId = item.serviceId,
        duration = item.duration,
        thumbnails = item.thumbnails,
        uploader = item.uploaderName,
        uploaderUrl = item.uploaderUrl,
        streamType = item.streamType
    )

    /**
     * Whether these two items should be treated as the same stream
     * for the sake of keeping the same player running when e.g. jumping between timestamps.
     */
    fun isSameItem(other: PlayQueueItem?): Boolean {
        if (other == null) {
            return false
        }
        // We assume that the same service & URL uniquely determines
        // that we can keep the same stream running.
        return serviceId == other.serviceId && url == other.url
    }

    fun getStream(): CompletableFuture<StreamInfo> {
        return ExtractorHelper.getStreamInfoFuture(serviceId, url, false)
            .whenComplete { _, throwable ->
                if (throwable != null) {
                    error = throwable.cause ?: throwable
                }
            }
    }

    companion object {
        const val RECOVERY_UNSET = Long.MIN_VALUE
        private const val EMPTY_STRING = ""

        /**
         * Public bridge for a Media3 queue item; does not couple the engine to the legacy queue.
         */
        @JvmStatic
        fun fromPublicItem(item: StreamInfoItem): PlayQueueItem {
            return PlayQueueItem(item)
        }
    }
}
