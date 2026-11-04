package org.schabi.newpipe.newui

import android.content.Context
import java.time.OffsetDateTime
import java.time.ZoneOffset
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.videopage.VideoRequest
import org.schabi.newpipe.R
import org.schabi.newpipe.database.stream.model.StreamEntity
import org.schabi.newpipe.extractor.localization.DateWrapper
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.util.ThemeHelper
import org.schabi.newpipe.util.image.ImageStrategy

/*
 * Conversions between the app's stored videos and the new screens' VideoItem.
 */

/**
 * A stored stream as the new screens show it. [progressMillis] is how far it was watched, and
 * [localId] the id the screen hands back to remove the entry again.
 */
internal fun StreamEntity.toVideoItem(progressMillis: Long?, localId: Long, channelAvatarUrl: String? = null) = VideoItem(
    serviceId = serviceId,
    url = url,
    title = title,
    channelName = uploader,
    channelUrl = uploaderUrl,
    channelAvatarUrl = channelAvatarUrl,
    thumbnailUrl = thumbnailUrl,
    durationSeconds = duration,
    viewCount = viewCount ?: -1,
    uploadedAt = uploadDate?.toInstant(),
    uploadedText = textualUploadDate,
    streamType = streamType,
    progress = watchedFraction(progressMillis, duration),
    playbackPositionSeconds = if (progressMillis != null && progressMillis > 0L) maxOf(1L, progressMillis / 1000L) else 0L,
    localId = localId
)

/** How much of a [durationSeconds] long video [progressMillis] covers, from 0 to 1. */
internal fun watchedFraction(progressMillis: Long?, durationSeconds: Long): Float {
    if (progressMillis == null || progressMillis <= 0 || durationSeconds <= 0) return 0f
    return (progressMillis / (durationSeconds * 1000f)).coerceIn(0f, 1f)
}

/** A video the extractor listed (a kiosk, a search) as the new screens show it. */
internal fun StreamInfoItem.toVideoItem() = VideoItem(
    serviceId = serviceId,
    url = url,
    title = name,
    channelName = uploaderName.orEmpty(),
    channelUrl = uploaderUrl,
    channelAvatarUrl = ImageStrategy.imageListToDbUrl(uploaderAvatars),
    thumbnailUrl = ImageStrategy.imageListToDbUrl(thumbnails),
    durationSeconds = duration,
    viewCount = viewCount,
    uploadedAt = uploadDate?.offsetDateTime()?.toInstant(),
    uploadedText = textualUploadDate,
    streamType = streamType,
    isShort = isShortFormContent
)

/** The item the old dialogs and players expect. */
internal fun VideoItem.toStreamInfoItem(): StreamInfoItem = StreamInfoItem(serviceId, url, title, streamType).also { item ->
    item.duration = durationSeconds
    item.uploaderName = channelName
    item.uploaderUrl = channelUrl
    item.thumbnails = ImageStrategy.dbUrlToImageList(thumbnailUrl)
    item.uploaderAvatars = ImageStrategy.dbUrlToImageList(channelAvatarUrl)
    if (viewCount >= 0) item.viewCount = viewCount
    item.textualUploadDate = uploadedText
    item.uploadDate = uploadedAt?.let { DateWrapper(OffsetDateTime.ofInstant(it, ZoneOffset.UTC)) }
    item.isShortFormContent = isShort
}

/** What the video page needs to open the video, with everything known shown at once. */
internal fun VideoItem.toVideoRequest() = VideoRequest(
    serviceId = serviceId,
    url = url,
    title = title,
    uploaderName = channelName,
    uploaderUrl = channelUrl,
    uploaderAvatarUrl = channelAvatarUrl,
    thumbnailUrl = thumbnailUrl,
    durationSeconds = durationSeconds
)

/** The app theme in the new screens' terms. */
internal fun uiTheme(context: Context): UiTheme = when (ThemeHelper.getThemeForService(context, -1)) {
    R.style.LightTheme -> UiTheme.LIGHT
    R.style.BlackTheme -> UiTheme.BLACK
    else -> UiTheme.DARK
}
