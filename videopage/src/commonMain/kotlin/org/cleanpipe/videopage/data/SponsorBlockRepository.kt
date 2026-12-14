package org.cleanpipe.videopage.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.cleanpipe.extractor.stream.HeatmapMarker
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * SponsorBlock segment categories supported by CleanPipe, with standard color markers.
 */
enum class SponsorCategory(val apiKey: String, val colorArgb: Long, val isPointHighlight: Boolean = false) {
    SPONSOR("sponsor", 0xFF00D400),
    SELF_PROMO("selfpromo", 0xFFFFFF00),
    INTERACTION("interaction", 0xFFCC00FF),
    INTRO("intro", 0xFF00FFFF),
    OUTRO("outro", 0xFF0202ED),
    PREVIEW("preview", 0xFF008FD6),
    FILLER("filler", 0xFF7300FF),
    MUSIC_OFFTOPIC("music_offtopic", 0xFFFF9900),
    POI_HIGHLIGHT("poi_highlight", 0xFFFF1684, isPointHighlight = true);

    companion object {
        val ALL_KEYS: List<String> = entries.map(SponsorCategory::apiKey)
        val DEFAULT_KEYS: Set<String> = setOf(
            SPONSOR.apiKey,
            SELF_PROMO.apiKey,
            INTERACTION.apiKey,
            INTRO.apiKey,
            OUTRO.apiKey,
            PREVIEW.apiKey,
            MUSIC_OFFTOPIC.apiKey,
            POI_HIGHLIGHT.apiKey
        )

        fun fromKey(key: String): SponsorCategory? = entries.firstOrNull { it.apiKey == key }
    }
}

/** How CleanPipe acts when playback enters a SponsorBlock segment. */
enum class SponsorSkipMode(val key: String) {
    MANUAL_BUTTON("button"),
    AUTO_SKIP("auto"),
    HIGHLIGHT_ONLY("highlight"),
    OFF("off");

    companion object {
        fun fromKey(key: String?): SponsorSkipMode =
            entries.firstOrNull { it.key == key } ?: MANUAL_BUTTON
    }
}

/** A single time-bounded SponsorBlock segment (or point highlight) in milliseconds. */
data class SponsorSegment(
    val uuid: String,
    val category: SponsorCategory,
    val startMs: Long,
    val endMs: Long
) {
    val isPointHighlight: Boolean get() = category.isPointHighlight
}

/**
 * Target returned by "Jump ahead" — either the end of a SponsorBlock skip segment,
 * a SponsorBlock point highlight (`category == SponsorCategory.POI_HIGHLIGHT`),
 * or a YouTube "Most Replayed" engagement peak (`category == null`).
 */
data class JumpAheadTarget(
    val targetMs: Long,
    val category: SponsorCategory?
)

/**
 * Privacy-preserving SponsorBlock client using k-anonymous SHA-256 4-hex-char hash prefixes
 * (`GET https://sponsor.ajay.app/api/skipSegments/<prefix>`).
 *
 * Uses a dedicated cookie-less [OkHttpClient] with strict timeouts and response size caps,
 * matching [ReturnYouTubeDislikeRepository]. Never sends YouTube cookies or account headers,
 * and silently returns an empty list on any error or timeout.
 */
object SponsorBlockRepository {
    private const val MAX_CACHE_ENTRIES = 128
    private const val MAX_RESPONSE_BYTES = 1_048_576L
    private const val MAX_SEGMENTS_PER_VIDEO = 64
    private const val LOOKAHEAD_SPONSOR_MS = 3_000L
    private const val MIN_REMAINING_SKIP_MS = 1_000L
    private const val HIGHLIGHT_MIN_LOOKAHEAD_MS = 3_000L
    private const val HEATMAP_MIN_LOOKAHEAD_MS = 5_000L
    private const val HEATMAP_MAX_LOOKAHEAD_MS = 180_000L
    private const val HEATMAP_PEAK_MIN_INTENSITY = 0.55
    private const val HEATMAP_PEAK_MIN_DELTA = 0.18
    private const val RETRY_DELAY_MS = 400L
    private const val USER_AGENT = "CleanPipe/1.0 (SponsorBlock)"
    private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    // Caches all fetched segments per videoId so category preference toggles apply instantly.
    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<String, List<SponsorSegment>>(
        MAX_CACHE_ENTRIES + 1,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, List<SponsorSegment>>
        ): Boolean = size > MAX_CACHE_ENTRIES
    }

    private val categoriesQueryJson: String =
        SponsorCategory.ALL_KEYS.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }

    /**
     * Fetches SponsorBlock segments for [videoId], filtered to [enabledCategoryKeys].
     * Always fail-silent: returns an empty list on network errors, 404s, or invalid IDs.
     */
    suspend fun fetchSegments(
        videoId: String,
        enabledCategoryKeys: Set<String>
    ): List<SponsorSegment> {
        val cleanId = videoId.trim()
        if (!VIDEO_ID_REGEX.matches(cleanId) || enabledCategoryKeys.isEmpty()) {
            return emptyList()
        }

        val cached = synchronized(cacheLock) { cache[cleanId] }
        if (cached != null) {
            return cached.filter { it.category.apiKey in enabledCategoryKeys }
        }

        val allSegments = withContext(Dispatchers.IO) {
            fetchWithRetry(cleanId)
        } ?: return emptyList()

        synchronized(cacheLock) {
            cache[cleanId] = allSegments
        }
        return allSegments.filter { it.category.apiKey in enabledCategoryKeys }
    }

    private suspend fun fetchWithRetry(cleanId: String): List<SponsorSegment>? {
        val hashPrefix = sha256Prefix4(cleanId)
        val url = HttpUrl.Builder()
            .scheme("https")
            .host("sponsor.ajay.app")
            .addPathSegments("api/skipSegments")
            .addPathSegment(hashPrefix)
            .addQueryParameter("categories", categoriesQueryJson)
            .addQueryParameter("actionTypes", "[\"skip\",\"poi\"]")
            .build()

        repeat(2) { attempt ->
            val outcome = runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                    when {
                        response.code == 404 -> emptyList()
                        response.isSuccessful -> {
                            val body = response.peekBody(MAX_RESPONSE_BYTES).string()
                            parseSegmentsForVideo(body, cleanId)
                        }
                        else -> null
                    }
                }
            }.getOrNull()

            if (outcome != null) return outcome
            if (attempt == 0) delay(RETRY_DELAY_MS)
        }
        return null
    }

    /**
     * Computes a "Jump ahead" target from [positionMs]:
     * 1. If playback is inside or within 3 seconds before an enabled SponsorBlock skip segment,
     *    jumps to the end of that segment.
     * 2. Else if a SponsorBlock Highlight (`poi_highlight`) lies ahead of [positionMs], jumps to
     *    the highlight.
     * 3. Otherwise, if [useHeatmapFallback] is enabled and YouTube provided Most Replayed
     *    [heatmap] markers, jumps to the next prominent replay peak ahead of [positionMs].
     */
    fun findJumpAheadTarget(
        positionMs: Long,
        durationMs: Long,
        segments: List<SponsorSegment>,
        heatmap: List<HeatmapMarker>,
        useHeatmapFallback: Boolean
    ): JumpAheadTarget? {
        val sponsorMatch = segments.firstOrNull { seg ->
            !seg.isPointHighlight &&
                positionMs >= seg.startMs - LOOKAHEAD_SPONSOR_MS &&
                positionMs < seg.endMs - MIN_REMAINING_SKIP_MS
        }
        if (sponsorMatch != null) {
            val clamped = if (durationMs > 0L) {
                sponsorMatch.endMs.coerceAtMost(durationMs)
            } else {
                sponsorMatch.endMs
            }
            if (clamped > positionMs + MIN_REMAINING_SKIP_MS) {
                return JumpAheadTarget(clamped, sponsorMatch.category)
            }
        }

        val highlightMatch = segments.firstOrNull { seg ->
            seg.isPointHighlight && seg.startMs > positionMs + HIGHLIGHT_MIN_LOOKAHEAD_MS
        }
        if (highlightMatch != null) {
            val clamped = if (durationMs > 0L) {
                highlightMatch.startMs.coerceAtMost(durationMs)
            } else {
                highlightMatch.startMs
            }
            return JumpAheadTarget(clamped, SponsorCategory.POI_HIGHLIGHT)
        }

        if (!useHeatmapFallback || heatmap.size < 5) {
            return null
        }

        val currentIntensity = heatmap.firstOrNull { marker ->
            positionMs in marker.startMillis until (marker.startMillis + marker.durationMillis)
        }?.intensity ?: 0.0

        val minTarget = positionMs + HEATMAP_MIN_LOOKAHEAD_MS
        val maxTarget = if (durationMs > 0L) {
            minOf(positionMs + HEATMAP_MAX_LOOKAHEAD_MS, durationMs - 3_000L)
        } else {
            positionMs + HEATMAP_MAX_LOOKAHEAD_MS
        }
        if (maxTarget <= minTarget) {
            return null
        }

        for (i in 1 until heatmap.lastIndex) {
            val m = heatmap[i]
            if (m.startMillis < minTarget || m.startMillis > maxTarget) continue
            val prev = heatmap[i - 1].intensity
            val next = heatmap[i + 1].intensity
            val isLocalPeak = m.intensity >= prev && m.intensity >= next
            if (isLocalPeak &&
                m.intensity >= HEATMAP_PEAK_MIN_INTENSITY &&
                m.intensity >= currentIntensity + HEATMAP_PEAK_MIN_DELTA
            ) {
                return JumpAheadTarget(m.startMillis, null)
            }
        }
        return null
    }

    internal fun sha256Prefix4(videoId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(videoId.toByteArray(Charsets.UTF_8))
        val b0 = digest[0].toInt() and 0xFF
        val b1 = digest[1].toInt() and 0xFF
        val hex = "0123456789abcdef"
        return charArrayOf(
            hex[b0 ushr 4],
            hex[b0 and 0x0F],
            hex[b1 ushr 4],
            hex[b1 and 0x0F]
        ).concatToString()
    }

    internal fun parseSegmentsForVideo(json: String, targetVideoId: String): List<SponsorSegment> {
        val root = MiniJsonReader(json).readValue() as? List<*> ?: return emptyList()
        val results = mutableListOf<SponsorSegment>()
        for (entry in root) {
            val videoObj = entry as? Map<*, *> ?: continue
            if (videoObj["videoID"] != targetVideoId) continue
            val rawSegments = videoObj["segments"] as? List<*> ?: continue
            for (rawSeg in rawSegments) {
                if (results.size >= MAX_SEGMENTS_PER_VIDEO) break
                val segObj = rawSeg as? Map<*, *> ?: continue
                val actionType = segObj["actionType"] as? String
                if (actionType != null && actionType != "skip" && actionType != "poi") continue
                val categoryKey = segObj["category"] as? String ?: continue
                val category = SponsorCategory.fromKey(categoryKey) ?: continue
                val bounds = segObj["segment"] as? List<*> ?: continue
                if (bounds.size < 2) continue
                val startSec = (bounds[0] as? Number)?.toDouble() ?: continue
                val endSec = (bounds[1] as? Number)?.toDouble() ?: continue
                if (!startSec.isFinite() || !endSec.isFinite()) continue
                val startMs = (startSec * 1000.0).toLong().coerceAtLeast(0L)
                val endMs = (endSec * 1000.0).toLong().coerceAtLeast(startMs)
                if (!category.isPointHighlight && endMs <= startMs + 250L) continue
                val uuid = (segObj["UUID"] as? String)?.takeIf { it.isNotBlank() }
                    ?: "${category.apiKey}:$startMs:$endMs"
                results += SponsorSegment(
                    uuid = uuid,
                    category = category,
                    startMs = startMs,
                    endMs = if (category.isPointHighlight) startMs else endMs
                )
            }
        }
        return results.sortedBy(SponsorSegment::startMs)
    }
}

/**
 * Minimal, allocation-light recursive-descent JSON reader so `:videopage` stays zero-dependency
 * on extra JSON libraries.
 */
private class MiniJsonReader(private val src: String) {
    private var pos = 0

    fun readValue(): Any? {
        skipWs()
        if (pos >= src.length) return null
        return when (src[pos]) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> readString()
            't' -> readLiteral("true", true)
            'f' -> readLiteral("false", false)
            'n' -> readLiteral("null", null)
            '-', in '0'..'9' -> readNumber()
            else -> null
        }
    }

    private fun readObject(): Map<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        pos++ // '{'
        skipWs()
        if (pos < src.length && src[pos] == '}') {
            pos++
            return map
        }
        while (pos < src.length) {
            skipWs()
            if (pos >= src.length || src[pos] != '"') break
            val key = readString()
            skipWs()
            if (pos >= src.length || src[pos] != ':') break
            pos++
            map[key] = readValue()
            skipWs()
            if (pos < src.length && src[pos] == ',') {
                pos++
                continue
            }
            if (pos < src.length && src[pos] == '}') {
                pos++
            }
            break
        }
        return map
    }

    private fun readArray(): List<Any?> {
        val list = ArrayList<Any?>()
        pos++ // '['
        skipWs()
        if (pos < src.length && src[pos] == ']') {
            pos++
            return list
        }
        while (pos < src.length) {
            list.add(readValue())
            skipWs()
            if (pos < src.length && src[pos] == ',') {
                pos++
                continue
            }
            if (pos < src.length && src[pos] == ']') {
                pos++
            }
            break
        }
        return list
    }

    private fun readString(): String {
        pos++ // '"'
        val sb = StringBuilder()
        while (pos < src.length) {
            val ch = src[pos++]
            if (ch == '"') return sb.toString()
            if (ch == '\\' && pos < src.length) {
                when (val esc = src[pos++]) {
                    '"', '\\', '/' -> sb.append(esc)
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        if (pos + 4 <= src.length) {
                            val hex = src.substring(pos, pos + 4)
                            hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                            pos += 4
                        }
                    }
                    else -> sb.append(esc)
                }
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun readNumber(): Double? {
        val start = pos
        if (pos < src.length && src[pos] == '-') pos++
        while (pos < src.length && (src[pos] in '0'..'9' || src[pos] == '.' ||
                src[pos] == 'e' || src[pos] == 'E' || src[pos] == '+' || src[pos] == '-')
        ) {
            pos++
        }
        return src.substring(start, pos).toDoubleOrNull()
    }

    private fun readLiteral(expected: String, result: Any?): Any? {
        if (src.startsWith(expected, pos)) {
            pos += expected.length
            return result
        }
        return null
    }

    private fun skipWs() {
        while (pos < src.length && src[pos] <= ' ') pos++
    }
}
