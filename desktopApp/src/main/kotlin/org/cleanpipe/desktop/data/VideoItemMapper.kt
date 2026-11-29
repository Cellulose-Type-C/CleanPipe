package org.cleanpipe.desktop.data

import java.time.Instant
import kotlinx.serialization.Serializable
import org.cleanpipe.desktop.hosts.DesktopPlayModeController
import org.cleanpipe.desktop.network.DesktopDownloader
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.videopage.VideoRequest
import org.cleanpipe.videopage.data.Images
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

internal fun StreamInfoItem.toVideoItem(progressMap: Map<String, Float> = emptyMap()): VideoItem = VideoItem(
    serviceId = serviceId,
    url = url,
    title = name,
    channelName = uploaderName.orEmpty(),
    channelUrl = uploaderUrl,
    channelAvatarUrl = uploaderAvatars.firstOrNull()?.url,
    thumbnailUrl = Images.best(thumbnails) ?: thumbnails.firstOrNull()?.url,
    durationSeconds = duration,
    viewCount = viewCount,
    uploadedAt = uploadDate?.offsetDateTime()?.toInstant(),
    uploadedText = textualUploadDate,
    streamType = streamType,
    isShort = isShortFormContent,
    progress = progressMap[url] ?: 0f
)

internal fun StreamInfo.toVideoItem(): VideoItem = VideoItem(
    serviceId = serviceId,
    url = url,
    title = name,
    channelName = uploaderName.orEmpty(),
    channelUrl = uploaderUrl,
    channelAvatarUrl = uploaderAvatars.firstOrNull()?.url,
    thumbnailUrl = Images.best(thumbnails) ?: thumbnails.firstOrNull()?.url,
    durationSeconds = duration,
    viewCount = viewCount,
    uploadedAt = uploadDate?.offsetDateTime()?.toInstant(),
    uploadedText = textualUploadDate,
    streamType = streamType,
    isShort = isShortFormContent
)

internal fun VideoItem.toVideoRequest(): VideoRequest = VideoRequest(
    serviceId = serviceId,
    url = url,
    title = title,
    uploaderName = channelName,
    uploaderUrl = channelUrl,
    uploaderAvatarUrl = channelAvatarUrl,
    thumbnailUrl = thumbnailUrl,
    durationSeconds = durationSeconds,
    startPositionMs = if (playbackPositionSeconds > 0 && !isWatched) playbackPositionSeconds * 1000L else -1L
)

internal fun VideoItem.toStreamInfoItem(): StreamInfoItem =
    StreamInfoItem(serviceId, url, title, streamType).apply {
        uploaderName = channelName
        uploaderUrl = channelUrl
        duration = durationSeconds
        viewCount = this@toStreamInfoItem.viewCount
        textualUploadDate = uploadedText
        isShortFormContent = isShort
    }

internal fun List<VideoItem>.withDatabaseProgress(db: DesktopDatabase): List<VideoItem> {
    if (isEmpty()) return this
    val progress = db.progressMap(map { it.serviceId to it.url })
    if (progress.isEmpty()) return this
    return map { item ->
        val p = progress[item.url] ?: 0f
        if (p > 0f && item.progress <= 0f) {
            val posSec = if (item.durationSeconds > 0) (p * item.durationSeconds).toLong() else 0L
            item.copy(progress = p, playbackPositionSeconds = posSec)
        } else item
    }
}
