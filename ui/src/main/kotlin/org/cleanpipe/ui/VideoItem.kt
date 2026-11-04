package org.cleanpipe.ui

import androidx.compose.runtime.Immutable
import java.time.Instant
import org.schabi.newpipe.extractor.stream.StreamType

/**
 * A video as the new screens show it, whatever list it comes from (the subscription feed, the
 * watch history, a playlist). The app builds these from its own storage.
 */
@Immutable
data class VideoItem(
    val serviceId: Int,
    val url: String,
    val title: String,
    val channelName: String,
    val channelUrl: String? = null,
    val channelAvatarUrl: String? = null,
    val thumbnailUrl: String? = null,
    /** In seconds; zero or less when unknown. */
    val durationSeconds: Long = -1,
    /** Negative when unknown. */
    val viewCount: Long = -1,
    val uploadedAt: Instant? = null,
    /** The service's own wording of the upload date, used when [uploadedAt] is unknown. */
    val uploadedText: String? = null,
    val streamType: StreamType = StreamType.VIDEO_STREAM,
    val isShort: Boolean = false,
    /** How much was watched, from 0 to 1. */
    val progress: Float = 0f,
    /** How many seconds were watched; 0 or less when unknown or unwatched. */
    val playbackPositionSeconds: Long = 0,
    /** The app's own id for this entry (for example the stream's row), used to remove it again. */
    val localId: Long = -1
) {
    val isLive: Boolean
        get() = streamType == StreamType.LIVE_STREAM || streamType == StreamType.AUDIO_LIVE_STREAM

    /** Whether the video was (nearly) watched to the end. */
    val isWatched: Boolean
        get() = progress >= WATCHED_FRACTION

    /** How many seconds of the video were watched, or 0 if unknown/unwatched. */
    val watchedSeconds: Long
        get() {
            val seconds = when {
                playbackPositionSeconds > 0 -> playbackPositionSeconds
                progress > 0f && durationSeconds > 0 -> (progress * durationSeconds).toLong()
                else -> 0L
            }
            if (durationSeconds > 0) {
                if (isWatched && durationSeconds - seconds <= 10) {
                    return durationSeconds
                }
                return seconds.coerceAtMost(durationSeconds)
            }
            return seconds
        }

    companion object {
        /** From here on a video counts as watched, as on YouTube. */
        const val WATCHED_FRACTION = 0.9f
    }
}
