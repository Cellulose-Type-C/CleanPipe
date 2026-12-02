package org.cleanpipe.app.playmode

import android.util.Log
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.cleanpipe.app.BuildConfig
import org.cleanpipe.app.DownloaderImpl
import org.cleanpipe.app.core.playback.queue.PlayQueueItem
import org.cleanpipe.ui.playmode.PlayModeLyricLine
import org.cleanpipe.ui.playmode.PlayModeLyricsStatus
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Looks lyrics up on LRCLIB (https://lrclib.net/docs), preferring time-synced LRC lyrics over
 * plain text so the Play mode sheet can follow playback.
 *
 * Absence and failure are different results: only exhausted, valid misses become
 * [PlayModeLyricsStatus.NOT_FOUND]; transport, service, rate-limit, timeout and parsing problems
 * raise a [LyricsException] so the player can show an error with a retry path.
 */
object LyricsRepository {
    /** Lyrics for one track, ready to be shown by the Play mode screen. */
    data class Lyrics(val status: PlayModeLyricsStatus, val lines: List<PlayModeLyricLine>)

    /** Why a lookup failed, kept apart from a valid "no lyrics" answer. */
    class LyricsException(
        val kind: Kind,
        message: String,
        cause: Throwable? = null,
        /** The delay requested by a 429 response, in milliseconds, when available. */
        val retryAfterMs: Long? = null
    ) : Exception(message, cause) {
        enum class Kind { NETWORK, TIMEOUT, HTTP, RATE_LIMIT, PARSE, CANCELLED }
    }

    /**
     * One lyrics lookup. [cancel] may be called from any thread; it stops the fallback chain and
     * cancels the active HTTP call.
     */
    class Lookup internal constructor(val generation: Int) {
        private val lock = Any()

        @Volatile
        private var cancelled = false
        private var call: Call? = null

        val isCancelled: Boolean
            get() = cancelled

        fun cancel() {
            val active = synchronized(lock) {
                cancelled = true
                call.also { call = null }
            }
            active?.cancel()
        }

        internal fun startCall(newCall: Call): Boolean = synchronized(lock) {
            if (cancelled) {
                newCall.cancel()
                false
            } else {
                call = newCall
                true
            }
        }

        internal fun endCall(finished: Call) {
            synchronized(lock) {
                if (call === finished) {
                    call = null
                }
            }
        }

        internal fun throwIfCancelled() {
            if (cancelled) {
                throw cancelledException()
            }
        }
    }

    private const val TAG = "LyricsRepository"
    private const val BASE_URL = "https://lrclib.net"

    private const val CONNECT_TIMEOUT_SECONDS = 5L
    private const val READ_TIMEOUT_SECONDS = 8L
    private const val CALL_TIMEOUT_MILLIS = 10_000L
    private const val WHOLE_LOOKUP_TIMEOUT_MILLIS = 20_000L

    /** LRCLIB asks clients to identify themselves with a real project address. */
    private val userAgent = "CleanPipe/" + BuildConfig.VERSION_NAME + " (https://newpipe.net)"

    private val sharedClient: OkHttpClient by lazy {
        DownloaderImpl.getInstance().client.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
            .build()
    }

    private val cooldownLock = Any()

    @Volatile
    private var rateLimitedUntilMillis = 0L

    /** Creates a cancellation handle for one lookup. */
    @JvmStatic
    fun newLookup(generation: Int): Lookup = Lookup(generation)

    /**
     * Looks up lyrics for [item]. Blocks the current thread; callers run it on an I/O scheduler.
     *
     * @throws LyricsException when the lookup could not produce a reliable answer.
     */
    @JvmStatic
    @Throws(LyricsException::class)
    fun fetch(item: PlayQueueItem, lookup: Lookup): Lyrics {
        val startedAt = System.nanoTime()
        checkRateLimit()
        val deadline = startedAt + TimeUnit.MILLISECONDS.toNanos(WHOLE_LOOKUP_TIMEOUT_MILLIS)
        val duration = item.duration.coerceAtLeast(0)
        val queries = queriesFor(item.title.orEmpty(), item.uploader.orEmpty())
        var attempt = 0

        for (query in queries) {
            lookup.throwIfCancelled()
            attempt++
            findExact(query, duration, deadline, lookup, attempt)?.let {
                lookup.throwIfCancelled()
                logLookupResult(lookup, startedAt, it)
                return it
            }
        }
        for (query in queries) {
            lookup.throwIfCancelled()
            attempt++
            findBestMatch(query, duration, deadline, lookup, attempt)?.let {
                lookup.throwIfCancelled()
                logLookupResult(lookup, startedAt, it)
                return it
            }
        }

        lookup.throwIfCancelled()
        val result = Lyrics(PlayModeLyricsStatus.NOT_FOUND, emptyList())
        logLookupResult(lookup, startedAt, result)
        return result
    }

    /**
     * YouTube titles are noisy, so ask LRCLIB a few ways: "Artist - Song" when the title has it,
     * and the channel's cleaned name as the artist. Exact lookups come first; searches tolerate
     * slightly different titles.
     */
    private fun queriesFor(rawTitle: String, rawUploader: String): List<Query> {
        val title = cleanTitle(rawTitle)
        if (title.isBlank()) return emptyList()
        val uploader = cleanUploader(rawUploader)
        val queries = mutableListOf<Query>()
        val dash = title.indexOf(" - ")
        if (dash > 0) {
            val artist = title.substring(0, dash).trim()
            val track = title.substring(dash + 3).trim()
            if (artist.isNotEmpty() && track.isNotEmpty()) {
                queries += Query(artist, track)
                if (uploader.isNotEmpty()) {
                    queries += Query(uploader, track)
                }
            }
        }
        queries += Query(uploader, title)
        return queries.distinct()
    }

    private fun findExact(
        query: Query,
        duration: Long,
        deadline: Long,
        lookup: Lookup,
        attempt: Int
    ): Lyrics? {
        if (query.artist.isBlank()) return null
        val params = mutableMapOf(
            "track_name" to query.track,
            "artist_name" to query.artist
        )
        if (duration > 0) {
            params["duration"] = duration.toString()
        }
        val url = apiUrl("/api/get", params)
        val body = request(url, "get", attempt, deadline, lookup, true) ?: return null
        val lyrics = toLyrics(parseObject(body, "get", attempt, lookup))
        return if (lyrics.status == PlayModeLyricsStatus.NOT_FOUND) null else lyrics
    }

    private fun findBestMatch(
        query: Query,
        duration: Long,
        deadline: Long,
        lookup: Lookup,
        attempt: Int
    ): Lyrics? {
        val params = mutableMapOf("track_name" to query.track)
        if (query.artist.isNotBlank()) {
            params["artist_name"] = query.artist
        }
        val url = apiUrl("/api/search", params)
        val body = request(url, "search", attempt, deadline, lookup, false) ?: return null
        val candidates = parseArray(body, "search", attempt, lookup)
        var best: JSONObject? = null
        var bestScore = Int.MAX_VALUE
        for (index in 0 until candidates.length()) {
            val candidate = candidates.optJSONObject(index) ?: continue
            val score = matchScore(candidate, query.track, duration)
            if (score < bestScore) {
                bestScore = score
                best = candidate
            }
        }
        if (best == null || bestScore > MAX_MATCH_SCORE) return null
        val lyrics = toLyrics(best)
        return if (lyrics.status == PlayModeLyricsStatus.NOT_FOUND) null else lyrics
    }

    /**
     * Runs one HTTP request, returning the body for a usable response and null for an expected
     * miss. Every call is bounded by both the per-call timeout and the remaining lookup deadline.
     */
    private fun request(
        url: HttpUrl,
        endpoint: String,
        attempt: Int,
        deadline: Long,
        lookup: Lookup,
        notFoundIsMiss: Boolean
    ): String? {
        val startedAt = System.nanoTime()
        lookup.throwIfCancelled()
        val remainingMillis = TimeUnit.NANOSECONDS.toMillis(deadline - startedAt)
        if (remainingMillis <= 0) {
            val exception = LyricsException(
                LyricsException.Kind.TIMEOUT,
                "Lyrics lookup exceeded its deadline"
            )
            logFailure(lookup, endpoint, attempt, startedAt, exception)
            throw exception
        }

        val callTimeout = minOf(CALL_TIMEOUT_MILLIS, remainingMillis)
        val client = if (callTimeout < CALL_TIMEOUT_MILLIS) {
            sharedClient.newBuilder()
                .callTimeout(callTimeout, TimeUnit.MILLISECONDS)
                .build()
        } else {
            sharedClient
        }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .build()
        val call = client.newCall(request)
        if (!lookup.startCall(call)) {
            throw cancelledException()
        }

        try {
            call.execute().use { response ->
                val elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
                Log.d(
                    TAG,
                    "lyrics generation=${lookup.generation} endpoint=$endpoint attempt=$attempt " +
                        "status=${response.code} elapsedMs=$elapsedMillis"
                )
                if (response.isSuccessful) {
                    lookup.throwIfCancelled()
                    val text = readBody(response, lookup)
                    lookup.throwIfCancelled()
                    return text
                }
                lookup.throwIfCancelled()
                when {
                    response.code == 404 && notFoundIsMiss -> return null

                    response.code == 429 -> {
                        val delayMillis = retryAfterMillis(
                            response.header("Retry-After"),
                            System.currentTimeMillis()
                        )
                        startRateLimitCooldown(delayMillis)
                        throw LyricsException(
                            LyricsException.Kind.RATE_LIMIT,
                            "LRCLIB rate limited the lyrics request",
                            retryAfterMs = delayMillis
                        )
                    }

                    response.code in 500..599 -> throw LyricsException(
                        LyricsException.Kind.HTTP,
                        "LRCLIB service error HTTP ${response.code}"
                    )

                    else -> throw LyricsException(
                        LyricsException.Kind.HTTP,
                        "LRCLIB request failed with HTTP ${response.code}"
                    )
                }
            }
        } catch (failure: LyricsException) {
            logFailure(lookup, endpoint, attempt, startedAt, failure)
            throw failure
        } catch (failure: IOException) {
            if (lookup.isCancelled) {
                throw cancelledException()
            }
            val timeout = failure is SocketTimeoutException || failure is InterruptedIOException
            val exception = LyricsException(
                if (timeout) LyricsException.Kind.TIMEOUT else LyricsException.Kind.NETWORK,
                "Could not reach LRCLIB",
                failure
            )
            logFailure(lookup, endpoint, attempt, startedAt, exception)
            throw exception
        } finally {
            lookup.endCall(call)
        }
    }

    private fun readBody(response: Response, lookup: Lookup): String {
        return try {
            response.body.string()
        } catch (failure: IOException) {
            if (lookup.isCancelled) {
                throw cancelledException()
            }
            throw LyricsException(
                LyricsException.Kind.NETWORK,
                "Could not read the LRCLIB response",
                failure
            )
        }
    }

    private fun parseObject(
        body: String,
        endpoint: String,
        attempt: Int,
        lookup: Lookup
    ): JSONObject {
        val startedAt = System.nanoTime()
        return try {
            JSONObject(body).also { lookup.throwIfCancelled() }
        } catch (failure: JSONException) {
            val exception = LyricsException(
                LyricsException.Kind.PARSE,
                "Unexpected LRCLIB payload",
                failure
            )
            logFailure(lookup, endpoint, attempt, startedAt, exception)
            throw exception
        }
    }

    private fun parseArray(
        body: String,
        endpoint: String,
        attempt: Int,
        lookup: Lookup
    ): JSONArray {
        val startedAt = System.nanoTime()
        return try {
            JSONArray(body).also { lookup.throwIfCancelled() }
        } catch (failure: JSONException) {
            val exception = LyricsException(
                LyricsException.Kind.PARSE,
                "Unexpected LRCLIB payload",
                failure
            )
            logFailure(lookup, endpoint, attempt, startedAt, exception)
            throw exception
        }
    }

    /** Prefers the same track name and a duration close to the stream's. */
    private fun matchScore(candidate: JSONObject, track: String, duration: Long): Int {
        val candidateDuration = candidate.optDouble("duration", Double.NaN)
        val durationPenalty = if (duration > 0 && !candidateDuration.isNaN()) {
            abs(candidateDuration - duration).toInt()
        } else {
            5
        }
        val namePenalty =
            if (candidate.optString("trackName").equals(track, ignoreCase = true)) 0 else 3
        val hasLyrics = !candidate.isNull("syncedLyrics") ||
            !candidate.isNull("plainLyrics") ||
            candidate.optBoolean("instrumental")
        return durationPenalty + namePenalty + if (hasLyrics) 0 else 10
    }

    private fun toLyrics(json: JSONObject): Lyrics {
        val synced = if (json.isNull("syncedLyrics")) null else json.optString("syncedLyrics")
        if (!synced.isNullOrBlank()) {
            val lines = parseLrc(synced)
            if (lines.isNotEmpty()) {
                return Lyrics(PlayModeLyricsStatus.READY, lines)
            }
        }
        val plain = if (json.isNull("plainLyrics")) null else json.optString("plainLyrics")
        if (!plain.isNullOrBlank()) {
            val lines = plain.lineSequence()
                .map(String::trim)
                .filter(String::isNotEmpty)
                .map { PlayModeLyricLine(-1, it) }
                .toList()
            if (lines.isNotEmpty()) {
                return Lyrics(PlayModeLyricsStatus.READY, lines)
            }
        }
        return if (json.optBoolean("instrumental")) {
            Lyrics(PlayModeLyricsStatus.INSTRUMENTAL, emptyList())
        } else {
            Lyrics(PlayModeLyricsStatus.NOT_FOUND, emptyList())
        }
    }

    /** Parses LRC text, dropping metadata tags and expanding lines with several time stamps. */
    private fun parseLrc(lrc: String): List<PlayModeLyricLine> {
        val lines = mutableListOf<PlayModeLyricLine>()
        lrc.lineSequence().forEach { raw ->
            var text = raw.trim()
            if (text.isEmpty() || lrcMetadata.matches(text)) return@forEach
            val starts = mutableListOf<Long>()
            while (true) {
                val match = lrcTimestamp.find(text) ?: break
                if (match.range.first != 0) break
                starts += match.toMillis()
                text = text.substring(match.range.last + 1).trimStart()
            }
            if (starts.isEmpty() || text.isEmpty()) return@forEach
            starts.forEach { start -> lines += PlayModeLyricLine(start, text) }
        }
        return lines.sortedBy(PlayModeLyricLine::startMs)
    }

    private fun MatchResult.toMillis(): Long {
        val minutes = groupValues[1].toLong()
        val seconds = groupValues[2].toLong()
        val millis = when (groupValues[3].length) {
            1 -> groupValues[3].toLong() * 100
            2 -> groupValues[3].toLong() * 10
            3 -> groupValues[3].toLong()
            else -> 0
        }
        return minutes * 60_000 + seconds * 1_000 + millis
    }

    private fun cleanTitle(raw: String): String = titleNoise
        .replace(raw, "")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()

    private fun cleanUploader(raw: String): String = raw
        .replace(Regex("""\s*-\s*topic$""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*official$""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*vevo$""", RegexOption.IGNORE_CASE), "")
        .trim()

    private fun apiUrl(path: String, params: Map<String, String>): HttpUrl {
        val builder = (BASE_URL + path).toHttpUrl().newBuilder()
        params.forEach { (key, value) -> builder.addQueryParameter(key, value) }
        return builder.build()
    }

    private fun checkRateLimit() {
        val remaining = rateLimitedUntilMillis - System.currentTimeMillis()
        if (remaining > 0) {
            Log.w(TAG, "lyrics lookup blocked by rate limit remainingMs=$remaining")
            throw LyricsException(
                LyricsException.Kind.RATE_LIMIT,
                "LRCLIB asked clients to wait",
                retryAfterMs = remaining
            )
        }
    }

    private fun startRateLimitCooldown(delayMillis: Long) {
        synchronized(cooldownLock) {
            rateLimitedUntilMillis =
                maxOf(rateLimitedUntilMillis, System.currentTimeMillis() + delayMillis)
        }
    }

    private fun cancelledException() = LyricsException(
        LyricsException.Kind.CANCELLED,
        "Lyrics lookup cancelled"
    )

    private fun logLookupResult(lookup: Lookup, startedAt: Long, lyrics: Lyrics) {
        val elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
        Log.d(
            TAG,
            "lyrics generation=${lookup.generation} result=${lyrics.status} " +
                "elapsedMs=$elapsedMillis"
        )
    }

    private fun logFailure(
        lookup: Lookup,
        endpoint: String,
        attempt: Int,
        startedAt: Long,
        failure: LyricsException
    ) {
        if (failure.kind == LyricsException.Kind.CANCELLED) {
            return
        }
        val elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
        Log.w(
            TAG,
            "lyrics generation=${lookup.generation} endpoint=$endpoint attempt=$attempt " +
                "category=${failure.kind} elapsedMs=$elapsedMillis ${failure.message}",
            failure
        )
    }

    /** A search result farther than this from the track is treated as a different recording. */
    private const val MAX_MATCH_SCORE = 10

    private val lrcMetadata = Regex(
        """^\[(ar|al|ti|by|offset|length|re|ve):.*]$""",
        RegexOption.IGNORE_CASE
    )
    private val lrcTimestamp = Regex("""^\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val titleNoise = Regex(
        """\s*[(\[][^)\]]*\b(?:official|lyrics?|lyric video|audio|video|visuali[sz]er|""" +
            """remaster(?:ed)?|hd|4k|8k|m/?v|music video)\b[^)\]]*[)\]]""",
        RegexOption.IGNORE_CASE
    )

    private data class Query(val artist: String, val track: String)
}

internal const val DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS = 60_000L
internal const val MAX_RATE_LIMIT_COOLDOWN_MILLIS = 3_600_000L

/** Retry-After seconds or an HTTP date, bounded so an invalid server cannot block lyrics forever. */
internal fun retryAfterMillis(header: String?, now: Long): Long {
    val numeric = header?.trim()?.toLongOrNull()
    if (numeric != null) {
        return if (numeric <= 0) {
            DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS
        } else {
            // Bound before multiplying, otherwise a large Long header overflows into a negative
            // delay and puts the cooldown in the past.
            numeric.coerceAtMost(MAX_RATE_LIMIT_COOLDOWN_MILLIS / 1_000L) * 1_000L
        }
    }
    val date = header?.trim()?.takeIf { it.isNotEmpty() } ?: return DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS
    val parsed = HTTP_DATE_FORMATS.firstNotNullOfOrNull { format ->
        runCatching { ZonedDateTime.parse(date, format) }.getOrNull()
    } ?: return DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS
    return (parsed.toInstant().toEpochMilli() - now).coerceIn(1_000L, MAX_RATE_LIMIT_COOLDOWN_MILLIS)
}

private val HTTP_DATE_FORMATS = listOf(
    DateTimeFormatter.RFC_1123_DATE_TIME,
    DateTimeFormatter.ofPattern("EEEE, dd-MMM-yy HH:mm:ss zzz", Locale.US)
)
