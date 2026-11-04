package org.schabi.newpipe.player.helper

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.player.playqueue.PlayQueue
import org.schabi.newpipe.player.playqueue.PlayQueueItem
import org.schabi.newpipe.player.playqueue.SinglePlayQueue

/** A Play Mode queue saved independently of playlists, watch history and the video player. */
object PlayModeSessionStore {
    private const val PREFERENCES = "play_mode_session"
    private const val KEY_QUEUE = "queue"
    private const val VERSION = 1

    /** Saves metadata and recovery positions, never expiring media links or account data. */
    @JvmStatic
    fun save(context: Context, queue: PlayQueue, positionMs: Long) {
        if (queue.isEmpty) {
            preferences(context).edit().remove(KEY_QUEUE).apply()
            return
        }
        try {
            val entries = JSONArray()
            queue.streams.forEachIndexed { index, item ->
                val thumbnails = JSONArray()
                item.thumbnails.forEach { image ->
                    thumbnails.put(
                        JSONObject().apply {
                            put("url", image.url)
                            put("height", image.height)
                            put("width", image.width)
                            put("resolution", image.estimatedResolutionLevel.name)
                        }
                    )
                }
                entries.put(
                    JSONObject().apply {
                        put("serviceId", item.serviceId)
                        put("url", item.url)
                        put("title", item.title)
                        put("duration", item.duration)
                        put("uploader", item.uploader)
                        put("uploaderUrl", item.uploaderUrl)
                        put("streamType", item.streamType.name)
                        put("thumbnails", thumbnails)
                        put("autoQueued", item.isAutoQueued)
                        put(
                            "positionMs",
                            if (index == queue.index && positionMs >= 0) {
                                positionMs
                            } else {
                                item.recoveryPosition
                            }
                        )
                    }
                )
            }
            val saved = JSONObject().apply {
                put("version", VERSION)
                put("index", queue.index.coerceIn(0, queue.size() - 1))
                put("name", queue.name ?: "")
                put("items", entries)
            }
            preferences(context).edit().putString(KEY_QUEUE, saved.toString()).apply()
        } catch (error: Exception) {
            // Keep the last valid session if a snapshot cannot be written.
            Log.e("PlayModeSessionStore", "Could not save Play Mode queue", error)
        }
    }

    /** Removes the saved session, so the next Play mode starts empty. */
    @JvmStatic
    fun clear(context: Context) {
        preferences(context).edit().remove(KEY_QUEUE).apply()
    }

    /** Restores the saved order and positions; stream URLs will be extracted again on playback. */
    @JvmStatic
    fun load(context: Context): PlayQueue? {
        val text = preferences(context).getString(KEY_QUEUE, null) ?: return null
        return try {
            val saved = JSONObject(text)
            if (saved.getInt("version") != VERSION) return null
            val entries = saved.getJSONArray("items")
            if (entries.length() == 0) return null
            val items = ArrayList<StreamInfoItem>(entries.length())
            for (index in 0 until entries.length()) {
                val entry = entries.getJSONObject(index)
                val url = entry.getString("url")
                val serviceId = entry.getInt("serviceId")
                // Only YouTube is supported by this app. Reject an incomplete snapshot intact.
                if (url.isBlank() || serviceId != 0) return null
                val streamType = runCatching {
                    StreamType.valueOf(entry.optString("streamType"))
                }.getOrDefault(StreamType.VIDEO_STREAM)
                val item = StreamInfoItem(serviceId, url, entry.optString("title"), streamType)
                item.duration = entry.optLong("duration", -1)
                item.uploaderName = entry.optString("uploader")
                item.uploaderUrl = entry.optString("uploaderUrl")
                val images = entry.optJSONArray("thumbnails") ?: JSONArray()
                item.thumbnails = (0 until images.length()).map { imageIndex ->
                    val image = images.getJSONObject(imageIndex)
                    val resolution = runCatching {
                        Image.ResolutionLevel.valueOf(image.optString("resolution"))
                    }.getOrDefault(Image.ResolutionLevel.UNKNOWN)
                    Image(
                        image.getString("url"),
                        image.optInt("height", -1),
                        image.optInt("width", -1),
                        resolution
                    )
                }
                items.add(item)
            }
            val queue = SinglePlayQueue(items, saved.getInt("index").coerceIn(0, items.lastIndex))
            queue.name = saved.optString("name").takeIf { it.isNotBlank() }
            for (index in items.indices) {
                val entry = entries.getJSONObject(index)
                queue.setRecovery(index, entry.optLong("positionMs", PlayQueueItem.RECOVERY_UNSET))
                queue.getItem(index)?.setAutoQueued(entry.optBoolean("autoQueued", false))
            }
            queue
        } catch (error: Exception) {
            Log.e("PlayModeSessionStore", "Could not restore Play Mode queue", error)
            null
        }
    }

    /** Waits for pending preference writes when the player or app is being closed. */
    @JvmStatic
    fun flush(context: Context) {
        val prefs = preferences(context)
        prefs.edit().putString(KEY_QUEUE, prefs.getString(KEY_QUEUE, null)).commit()
    }

    private fun preferences(context: Context) = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
}
