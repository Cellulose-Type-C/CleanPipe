package org.cleanpipe.videopage.data

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Fetches community-sourced YouTube dislike counts from Return YouTube Dislike.
 * Failures are silently ignored so playback and video details never block on third-party data.
 */
internal object ReturnYouTubeDislikeRepository {
    private val BASE_URL = "https://returnyoutubedislikeapi.com/votes".toHttpUrl()
    private const val MAX_CACHE_ENTRIES = 128
    private const val MAX_RESPONSE_BYTES = 64L * 1024L
    private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,64}$")
    private val DISLIKES_REGEX = Regex("\"dislikes\"\\s*:\\s*(\\d+)")

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    private val cache = object : LinkedHashMap<String, Long>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    suspend fun fetchDislikes(videoId: String): Long? {
        val cleanId = videoId.trim()
        if (!VIDEO_ID_REGEX.matches(cleanId)) return null
        synchronized(cache) {
            cache[cleanId]?.let { return it }
        }
        val count: Long? = withContext(Dispatchers.IO) {
            runCatching {
                val url = BASE_URL.newBuilder()
                    .addQueryParameter("videoId", cleanId)
                    .build()
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@runCatching null
                    val body = response.peekBody(MAX_RESPONSE_BYTES).string()
                    DISLIKES_REGEX.find(body)?.groupValues?.getOrNull(1)?.toLongOrNull()
                }
            }.getOrNull()
        }
        if (count != null) {
            synchronized(cache) {
                cache[cleanId] = count
            }
        }
        return count
    }
}
