package org.schabi.newpipe.core.playback

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Versioned, metadata-only audio session. No media URLs, cookies, or account data are stored. */
object Media3SessionStore {
    private const val PREFERENCES = "media3_playback_session"
    private const val KEY_SESSION = "session"
    private const val VERSION = 2

    data class Item(
        val serviceId: Int,
        val url: String,
        val title: String,
        val uploader: String,
        val thumbnailUrl: String?,
        val durationSeconds: Long
    )

    data class Session(
        val items: List<Item>,
        val index: Int,
        val positionMs: Long,
        val queueTitle: String? = null
    )

    fun save(context: Context, session: Session) {
        val entries = JSONArray()
        session.items.forEach {
            entries.put(
                JSONObject().apply {
                    put("serviceId", it.serviceId)
                    put("url", it.url)
                    put("title", it.title)
                    put("uploader", it.uploader)
                    put("thumbnailUrl", it.thumbnailUrl ?: "")
                    put("durationSeconds", it.durationSeconds)
                }
            )
        }
        val document = JSONObject().apply {
            put("version", VERSION)
            put("index", session.index)
            put("positionMs", session.positionMs)
            put("queueTitle", session.queueTitle ?: "")
            put("items", entries)
        }.toString()
        preferences(context).edit().putString(KEY_SESSION, document).apply()
    }

    fun load(context: Context): Session? {
        val text = preferences(context).getString(KEY_SESSION, null) ?: return null
        return runCatching {
            val document = JSONObject(text)
            require(document.getInt("version") in 1..VERSION)
            val entries = document.getJSONArray("items")
            val items = (0 until entries.length()).map { index ->
                val item = entries.getJSONObject(index)
                Item(
                    serviceId = item.getInt("serviceId"),
                    url = item.getString("url"),
                    title = item.optString("title"),
                    uploader = item.optString("uploader"),
                    thumbnailUrl = item.optString("thumbnailUrl").ifBlank { null },
                    durationSeconds = item.optLong("durationSeconds", -1)
                )
            }.filter { it.url.isNotBlank() }
            if (items.isEmpty()) return null
            Session(
                items,
                document.optInt("index").coerceIn(0, items.lastIndex),
                document.optLong("positionMs", -1),
                document.optString("queueTitle").ifBlank { null }
            )
        }.getOrNull()
    }

    fun clear(context: Context) {
        preferences(context).edit().remove(KEY_SESSION).apply()
    }

    private fun preferences(context: Context): SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
}
