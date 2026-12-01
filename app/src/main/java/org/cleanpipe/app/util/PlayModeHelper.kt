@file:JvmName("PlayModeHelper")

package org.cleanpipe.app.util

import android.content.Context
import org.cleanpipe.app.core.playback.Media3Playback
import org.cleanpipe.app.core.playback.queue.PlayQueue
import org.cleanpipe.app.util.image.ImageStrategy
import org.cleanpipe.videopage.VideoRequest

/** Converts a playlist/share queue to the immutable requests consumed by Media3. */
@JvmName("toRequests")
fun PlayQueue.toVideoRequests(): List<VideoRequest> = streams.map { item ->
    VideoRequest(
        serviceId = item.serviceId,
        url = item.url,
        title = item.title,
        uploaderName = item.uploader,
        uploaderUrl = item.uploaderUrl,
        thumbnailUrl = ImageStrategy.choosePreferredImage(item.thumbnails),
        durationSeconds = item.duration
    )
}

@JvmName("play")
fun PlayQueue.play(context: Context, resumePlayback: Boolean, playWhenReady: Boolean = true) {
    val requests = toVideoRequests()
    if (requests.isEmpty()) return
    val index = index.coerceIn(requests.indices)
    val recovery = getItem(index)?.recoveryPosition
    val position = if (resumePlayback) {
        if (recovery != null && recovery >= 0L) recovery else -1L
    } else {
        0L
    }
    Media3Playback.playQueue(context.applicationContext, requests, index, position, playWhenReady, name)
}

@JvmName("enqueueInPlayMode")
fun PlayQueue.enqueueInPlayMode(context: Context): Boolean = enqueue(context, next = false)

@JvmName("enqueueNext")
fun PlayQueue.enqueueNextInPlayMode(context: Context): Boolean = enqueue(context, next = true)

fun PlayQueue.enqueue(context: Context, next: Boolean): Boolean {
    if (!Media3Playback.isAudioActive() || isEmpty) return false
    return Media3Playback.enqueue(toVideoRequests(), next)
}
