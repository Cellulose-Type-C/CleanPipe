package org.cleanpipe.videopage

import org.cleanpipe.videopage.data.Images
import org.schabi.newpipe.extractor.stream.StreamInfoItem

expect interface PlatformParcelable

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
expect annotation class PlatformParcelize()

/**
 * What to show on the video page.
 *
 * Everything except [serviceId] and [url] is optional preview data, usually copied from the list
 * item the user tapped. The page shows it immediately while the full stream info loads.
 */
@PlatformParcelize
data class VideoRequest(
    val serviceId: Int,
    val url: String,
    val title: String? = null,
    val uploaderName: String? = null,
    val uploaderUrl: String? = null,
    val uploaderAvatarUrl: String? = null,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long = -1,
    /** Where to start, in milliseconds. A negative value means "resume or start from 0". */
    val startPositionMs: Long = -1
) : PlatformParcelable {
    companion object {
        /** A request carrying everything a list item already knows, for an instant first look. */
        fun of(item: StreamInfoItem, startPositionMs: Long = -1) = VideoRequest(
            serviceId = item.serviceId,
            url = item.url,
            title = item.name,
            uploaderName = item.uploaderName,
            uploaderUrl = item.uploaderUrl,
            uploaderAvatarUrl = Images.small(item.uploaderAvatars),
            thumbnailUrl = Images.best(item.thumbnails),
            durationSeconds = item.duration,
            startPositionMs = startPositionMs
        )
    }
}
