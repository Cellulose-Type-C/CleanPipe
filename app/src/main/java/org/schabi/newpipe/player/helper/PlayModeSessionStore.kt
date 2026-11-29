package org.schabi.newpipe.player.helper

import android.content.Context
import android.os.Process
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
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
    private const val TAG = "PlayModeSessionStore"
    private const val PREFERENCES = "play_mode_session"
    private const val KEY_QUEUE = "queue"
    private const val VERSION = 1

    /**
     * Serializing a long queue is real work (every item with all of its thumbnails), so it runs
     * on this thread and not on the main one, where it used to fire on every buffering flap,
     * seek and queue edit. Saves run in submission order on one thread, so the last one wins.
     */
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "PlayModeSessionStore").apply {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        }
    }

    /** The latest serialized state, so a load never reads the disk one save behind. */
    @Volatile
    private var pendingJson: String? = null

    private var lastWrite: Future<*>? = null
    private var generation = 0L

    /** Everything the serialization needs, read once on the thread the queue lives on. */
    private class Item(
        val serviceId: Int,
        val url: String?,
        val title: String?,
        val duration: Long,
        val uploader: String?,
        val uploaderUrl: String?,
        val streamType: StreamType,
        val thumbnails: List<Image>,
        val autoQueued: Boolean,
        val positionMs: Long
    )

    private class Snapshot(
        val index: Int,
        val name: String?,
        val items: List<Item>
    )

    /** Saves metadata and recovery positions, never expiring media links or account data. */
    @JvmStatic
    fun save(context: Context, queue: PlayQueue, positionMs: Long) {
        if (queue.isEmpty) {
            clear(context)
            return
        }
        val snapshot = snapshotOf(queue, positionMs)
        val savedGeneration = ++generation
        lastWrite = executor.submit {
            try {
                val saved = serialize(snapshot)
                if (savedGeneration != generation) return@submit
                synchronized(this) {
                    // A clear or newer save must not be undone by a late background write.
                    if (savedGeneration != generation) return@submit
                    pendingJson = saved
                    preferences(context).edit().putString(KEY_QUEUE, saved).apply()
                }
            } catch (error: Exception) {
                // Keep the last valid session if a snapshot cannot be written.
                Log.e(TAG, "Could not save Play Mode queue", error)
            }
        }
    }

    /** Removes the saved session, so the next Play mode starts empty. */
    @JvmStatic
    @Synchronized
    fun clear(context: Context) {
        generation++
        lastWrite?.cancel(true)
        lastWrite = null
        pendingJson = null
        preferences(context).edit().remove(KEY_QUEUE).apply()
    }

    /** Restores the saved order and positions; stream URLs will be extracted again on playback. */
    @JvmStatic
    fun load(context: Context): PlayQueue? {
        val text = pendingJson ?: preferences(context).getString(KEY_QUEUE, null) ?: return null
        return try {
            parse(text)
        } catch (error: Exception) {
            Log.e(TAG, "Could not restore Play Mode queue", error)
            null
        }
    }

    /** Waits for pending preference writes when the player or app is being closed. */
    @JvmStatic
    fun flush(context: Context) {
        try {
            lastWrite?.get(2, TimeUnit.SECONDS)
        } catch (error: Exception) {
            Log.w(TAG, "Did not finish the last Play Mode queue save in time", error)
        }
        val prefs = preferences(context)
        if (pendingJson == null) {
            prefs.edit().remove(KEY_QUEUE).apply()
        } else {
            pendingJson?.let { prefs.edit().putString(KEY_QUEUE, it).apply() }
        }
        // Committing the current value forces every queued apply() of this file to disk.
        prefs.edit().putString(KEY_QUEUE, prefs.getString(KEY_QUEUE, null)).commit()
    }

    /** Reads the queue fields on the calling thread; the queue mutates on the main one. */
    private fun snapshotOf(queue: PlayQueue, positionMs: Long): Snapshot {
        val streams = ArrayList(queue.streams)
        val currentIndex = queue.index.coerceIn(0, streams.lastIndex)
        val items = ArrayList<Item>(streams.size)
        for (index in streams.indices) {
            val item = streams[index]
            items.add(
                Item(
                    serviceId = item.serviceId,
                    url = item.url,
                    title = item.title,
                    duration = item.duration,
                    uploader = item.uploader,
                    uploaderUrl = item.uploaderUrl,
                    streamType = item.streamType,
                    thumbnails = item.thumbnails,
                    autoQueued = item.isAutoQueued,
                    positionMs = if (index == currentIndex && positionMs >= 0) {
                        positionMs
                    } else {
                        item.recoveryPosition
                    }
                )
            )
        }
        return Snapshot(index = currentIndex, name = queue.name, items = items)
    }

    private fun serialize(snapshot: Snapshot): String {
        val entries = JSONArray()
        snapshot.items.forEachIndexed { index, item ->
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
                    put("autoQueued", item.autoQueued)
                    put("positionMs", item.positionMs)
                }
            )
        }
        return JSONObject().apply {
            put("version", VERSION)
            put("index", snapshot.index)
            put("name", snapshot.name ?: "")
            put("items", entries)
        }.toString()
    }

    private fun parse(text: String): PlayQueue? {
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
        return queue
    }

    private fun preferences(context: Context) = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
}
