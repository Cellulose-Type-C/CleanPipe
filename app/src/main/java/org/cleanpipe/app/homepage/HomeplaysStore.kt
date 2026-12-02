package org.cleanpipe.app.homepage

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import java.time.Instant
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import org.cleanpipe.app.R
import org.cleanpipe.extractor.stream.StreamType
import org.cleanpipe.home.HomeplaysCache
import org.cleanpipe.home.HomeplaysSelection
import org.cleanpipe.home.HomeplaysSettings
import org.cleanpipe.home.cleanHomeplaysPhrase
import org.cleanpipe.ui.VideoItem
import org.json.JSONArray
import org.json.JSONObject

/**
 * Storage for Homeplays: the choices and the on/off switch stay on the device, and the last feed
 * is kept as a short-lived cache. The old "Show subscriptions on Home" value is only read, never
 * changed, so the migration notice can be shown once without touching anything else.
 */
class HomeplaysStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = PreferenceManager.getDefaultSharedPreferences(app)

    // The feed cache lives in its own file: SharedPreferences rewrite the whole file on every
    // commit, and a ~100 KB JSON inside the default prefs inflated every unrelated write there.
    private val cachePrefs = app.getSharedPreferences("homeplays_cache", Context.MODE_PRIVATE)
    private val enabledKey = app.getString(R.string.homeplays_enabled_key)
    private val adaptiveKey = app.getString(R.string.home_feed_adaptive_key)
    private val selectionsKey = app.getString(R.string.homeplays_selections_key)
    private val cacheKey = app.getString(R.string.homeplays_cache_key)
    private val legacyNoticeKey = app.getString(R.string.homeplays_legacy_notice_dismissed_key)
    private val legacySettingKey = app.getString(R.string.show_subscriptions_on_home_key)

    init {
        // One-time move out of the default prefs file.
        val legacy = prefs.getString(cacheKey, null)
        if (legacy != null) {
            if (cachePrefs.getString(cacheKey, null) == null) {
                cachePrefs.edit { putString(cacheKey, legacy) }
            }
            prefs.edit { remove(cacheKey) }
        }
    }

    /** The preferences whose changes the Home screen listens to. */
    private val watched = setOf(enabledKey, adaptiveKey, selectionsKey, legacyNoticeKey, legacySettingKey)

    fun settings(): HomeplaysSettings = HomeplaysSettings(
        enabled = prefs.getBoolean(enabledKey, false),
        adaptive = prefs.getBoolean(adaptiveKey, true),
        selections = selectionsFromJson(prefs.getString(selectionsKey, null)),
        legacySubscriptionsOnHome = prefs.getBoolean(legacySettingKey, false),
        legacyNoticeDismissed = prefs.getBoolean(legacyNoticeKey, false)
    )

    fun settingsFlow(): Flow<HomeplaysSettings> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key in watched) trySend(settings())
        }
        trySend(settings())
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    /** Saves the choices and enables Homeplays; the old setting is left as it was. */
    fun save(settings: HomeplaysSettings) {
        val previousSelections = prefs.getString(selectionsKey, null)
        val selections = selectionsToJson(settings.selections)
        prefs.edit {
            putBoolean(enabledKey, settings.enabled)
            putBoolean(adaptiveKey, settings.adaptive)
            putString(selectionsKey, selections)
            putBoolean(legacyNoticeKey, true)
        }
        // A saved feed only belongs to the choices which produced it.
        if (previousSelections != selections) {
            cachePrefs.edit { remove(cacheKey) }
        }
    }

    fun setEnabled(enabled: Boolean) {
        prefs.edit {
            putBoolean(enabledKey, enabled)
            if (enabled) putBoolean(legacyNoticeKey, true)
        }
    }

    fun reset() {
        prefs.edit {
            remove(enabledKey)
            remove(adaptiveKey)
            remove(selectionsKey)
            putBoolean(legacyNoticeKey, true)
        }
        cachePrefs.edit { remove(cacheKey) }
    }

    fun dismissLegacyNotice() {
        prefs.edit { putBoolean(legacyNoticeKey, true) }
    }

    fun cache(): HomeplaysCache? {
        val text = cachePrefs.getString(cacheKey, null) ?: return null
        return runCatching {
            val json = JSONObject(text)
            val videos = json.optJSONArray("videos") ?: return null
            val items = buildList {
                for (i in 0 until videos.length()) {
                    val item = videos.optJSONObject(i) ?: continue
                    videoFromJson(item)?.let(::add)
                }
            }
            if (items.isEmpty()) return null
            HomeplaysCache(
                videos = items,
                savedAt = Instant.ofEpochMilli(json.optLong("savedAt")),
                key = json.optString("key")
            )
        }.getOrNull()
    }

    fun saveCache(cache: HomeplaysCache) {
        val json = JSONObject().apply {
            put("key", cache.key)
            put("savedAt", cache.savedAt.toEpochMilli())
            put(
                "videos",
                JSONArray().apply {
                    cache.videos.forEach { put(videoToJson(it)) }
                }
            )
        }
        cachePrefs.edit { putString(cacheKey, json.toString()) }
    }

    private fun selectionsToJson(selections: List<HomeplaysSelection>): String = JSONArray().apply {
        selections.forEach { selection ->
            put(
                JSONObject().apply {
                    put("broad", selection.broadId)
                    put("areas", JSONArray(selection.areaIds.toList()))
                    put(
                        "topics",
                        JSONObject().apply {
                            selection.topics.forEach { (area, topics) ->
                                put(area, JSONArray(topics.toList()))
                            }
                        }
                    )
                    selection.customPhrase?.let { put("phrase", it) }
                }
            )
        }
    }.toString()

    private fun selectionsFromJson(text: String?): List<HomeplaysSelection> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(text)
            buildList {
                for (i in 0 until array.length()) {
                    val json = array.optJSONObject(i) ?: continue
                    val broad = json.optString("broad").takeIf { it.isNotBlank() } ?: continue
                    val areas = json.optJSONArray("areas").toStringSet()
                    val topicsJson = json.optJSONObject("topics")
                    val topics = buildMap {
                        if (topicsJson != null) {
                            for (key in topicsJson.keys()) {
                                put(key, topicsJson.optJSONArray(key).toStringSet())
                            }
                        }
                    }
                    val phrase = json.optString("phrase")
                        .takeIf { it.isNotBlank() }
                        ?.let(::cleanHomeplaysPhrase)
                    add(HomeplaysSelection(broad, areas, topics, phrase))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun videoToJson(video: VideoItem): JSONObject = JSONObject().apply {
        put("serviceId", video.serviceId)
        put("url", video.url)
        put("title", video.title)
        put("channelName", video.channelName)
        put("channelUrl", video.channelUrl ?: JSONObject.NULL)
        put("channelAvatarUrl", video.channelAvatarUrl ?: JSONObject.NULL)
        put("thumbnailUrl", video.thumbnailUrl ?: JSONObject.NULL)
        put("durationSeconds", video.durationSeconds)
        put("viewCount", video.viewCount)
        put("uploadedAt", video.uploadedAt?.toEpochMilli() ?: JSONObject.NULL)
        put("uploadedText", video.uploadedText ?: JSONObject.NULL)
        put("streamType", video.streamType.name)
        put("isShort", video.isShort)
        put("progress", video.progress.toDouble())
        put("playbackPositionSeconds", video.playbackPositionSeconds)
        put("localId", video.localId)
    }

    private fun videoFromJson(json: JSONObject): VideoItem? = runCatching {
        VideoItem(
            serviceId = json.optInt("serviceId"),
            url = json.getString("url"),
            title = json.optString("title"),
            channelName = json.optString("channelName"),
            channelUrl = json.optStringOrNull("channelUrl"),
            channelAvatarUrl = json.optStringOrNull("channelAvatarUrl"),
            thumbnailUrl = json.optStringOrNull("thumbnailUrl"),
            durationSeconds = json.optLong("durationSeconds", -1),
            viewCount = json.optLong("viewCount", -1),
            uploadedAt = if (json.isNull("uploadedAt")) null else Instant.ofEpochMilli(json.optLong("uploadedAt")),
            uploadedText = json.optStringOrNull("uploadedText"),
            streamType = runCatching { StreamType.valueOf(json.optString("streamType")) }
                .getOrDefault(StreamType.VIDEO_STREAM),
            isShort = json.optBoolean("isShort"),
            progress = json.optDouble("progress", 0.0).toFloat(),
            playbackPositionSeconds = json.optLong("playbackPositionSeconds", 0),
            localId = json.optLong("localId", -1)
        )
    }.getOrNull()

    private fun JSONObject.optStringOrNull(name: String): String? = if (isNull(name)) null else optString(name).takeIf { it.isNotEmpty() }

    private fun JSONArray?.toStringSet(): Set<String> {
        if (this == null) return emptySet()
        val result = LinkedHashSet<String>()
        for (i in 0 until length()) {
            optString(i).takeIf { it.isNotBlank() }?.let(result::add)
        }
        return result
    }
}
