package org.schabi.newpipe.homepage

import android.content.Context
import androidx.preference.PreferenceManager
import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.rx3.await
import kotlinx.coroutines.withContext
import org.cleanpipe.home.HomeAdaptiveSource
import org.cleanpipe.home.cleanHomeplaysPhrase
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.database.stream.StreamStatisticsEntry

/**
 * Derives search queries from the user's watch history (channels and video topics watched
 * frequently and recently). Strictly active only when Home feed is enabled. Has no dependency
 * on or relation to self-selected survey interests.
 */
class AppHomeAdaptiveSource(context: Context) : HomeAdaptiveSource {
    private val app = context.applicationContext
    private val database = NewPipeDatabase.getInstance(app)
    private val prefs = PreferenceManager.getDefaultSharedPreferences(app)

    private val homeplaysEnabledKey = app.getString(R.string.homeplays_enabled_key)
    private val adaptiveKey = app.getString(R.string.home_feed_adaptive_key)
    private val watchHistoryKey = app.getString(R.string.enable_watch_history_key)

    override suspend fun normallyWatchedQueries(): List<String> = withContext(Dispatchers.IO) {
        // Only happens when home feed is turned on.
        val homeEnabled = prefs.getBoolean(homeplaysEnabledKey, false)
        if (!homeEnabled) return@withContext emptyList()

        // Gated by adaptive setting and watch history setting.
        val adaptiveEnabled = prefs.getBoolean(adaptiveKey, true)
        val historyEnabled = prefs.getBoolean(watchHistoryKey, true)
        if (!adaptiveEnabled || !historyEnabled) return@withContext emptyList()

        val statistics: List<StreamStatisticsEntry> = runCatching {
            database.streamHistoryDAO().getStatistics().firstOrError().await()
        }.getOrNull().orEmpty()

        if (statistics.isEmpty()) return@withContext emptyList()

        deriveQueries(statistics)
    }

    private fun deriveQueries(statistics: List<StreamStatisticsEntry>): List<String> {
        val now = OffsetDateTime.now(ZoneOffset.UTC)

        // Weight entries based on recency, repeat views, and completion rate
        val weightedEntries = statistics.mapNotNull { entry ->
            val channel = entry.streamEntity.uploader.trim()
            val title = entry.streamEntity.title.trim()
            if (channel.isEmpty() && title.isEmpty()) return@mapNotNull null

            val daysAgo = runCatching {
                Duration.between(entry.latestAccessDate, now).toDays().coerceAtLeast(0)
            }.getOrDefault(30L)

            val recencyMultiplier = when {
                daysAgo <= 3 -> 3.0
                daysAgo <= 7 -> 2.5
                daysAgo <= 14 -> 2.0
                daysAgo <= 30 -> 1.5
                daysAgo <= 60 -> 1.2
                else -> 1.0
            }

            val watchCount = entry.watchCount.coerceAtLeast(1)
            val repeatMultiplier = 1.0 + (watchCount - 1) * 0.4

            val durationMs = entry.streamEntity.duration * 1000L
            val completionMultiplier = if (durationMs > 0 && entry.progressMillis != null) {
                val fraction = entry.progressMillis.toDouble() / durationMs
                when {
                    fraction >= 0.7 -> 1.3
                    fraction >= 0.3 -> 1.0
                    fraction < 0.1 -> 0.5
                    else -> 0.8
                }
            } else {
                1.0
            }

            val score = recencyMultiplier * repeatMultiplier * completionMultiplier
            ScoredEntry(entry, channel, title, score, watchCount)
        }

        if (weightedEntries.isEmpty()) return emptyList()

        // 1. Channel Ranking
        val channelScores = mutableMapOf<String, Double>()
        val channelCounts = mutableMapOf<String, Int>()
        for (item in weightedEntries) {
            if (item.channel.isNotEmpty() && !item.channel.equals("Unknown", ignoreCase = true)) {
                channelScores[item.channel] = (channelScores[item.channel] ?: 0.0) + item.score
                channelCounts[item.channel] = (channelCounts[item.channel] ?: 0) + 1
            }
        }

        val rankedChannels = channelScores.entries
            .map { (channel, score) ->
                val count = channelCounts[channel] ?: 1
                val habitBonus = if (count > 1) 1.2 else 1.0
                channel to (score * habitBonus)
            }
            .sortedByDescending { it.second }
            .map { it.first }

        // 2. Topic extraction from watched video titles
        val topVideos = weightedEntries.sortedByDescending { it.score }.take(30)
        val topicQueries = topVideos.mapNotNull { extractTopic(it.title, it.channel) }
            .distinctBy { it.lowercase() }

        // 3. Interleave top channels and topics
        val interleaved = mutableListOf<String>()
        val channelIter = rankedChannels.iterator()
        val topicIter = topicQueries.iterator()

        while (channelIter.hasNext() || topicIter.hasNext()) {
            if (channelIter.hasNext()) interleaved.add(channelIter.next())
            if (channelIter.hasNext()) interleaved.add(channelIter.next())
            if (topicIter.hasNext()) interleaved.add(topicIter.next())
        }

        return interleaved
            .map(::cleanHomeplaysPhrase)
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .take(MAX_ADAPTIVE_QUERIES)
    }

    private fun extractTopic(title: String, channel: String): String? {
        var text = title
            .replace(BRACKET_REGEX, " ")
            .replace(PAREN_REGEX, " ")
            .replace(PUNCTUATION_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()

        if (channel.isNotBlank()) {
            text = text.replace(channel, "", ignoreCase = true).trim()
        }

        val words = text.split(" ").filter { word ->
            val lower = word.lowercase()
            lower.length in 3..25 && lower !in STOP_WORDS
        }
        if (words.isEmpty()) return null

        val phrase = words.take(4).joinToString(" ")
        return phrase.takeIf { it.length >= 3 }
    }

    private data class ScoredEntry(
        val entry: StreamStatisticsEntry,
        val channel: String,
        val title: String,
        val score: Double,
        val watchCount: Long
    )

    private companion object {
        const val MAX_ADAPTIVE_QUERIES = 12
        val BRACKET_REGEX = Regex("\\[.*?\\]")
        val PAREN_REGEX = Regex("\\(.*?\\)")
        val PUNCTUATION_REGEX = Regex("[|•·/\\\\#_—–\\-~:!?\"',;]+")
        val WHITESPACE_REGEX = Regex("\\s+")

        val STOP_WORDS = setOf(
            "the", "a", "an", "and", "or", "in", "on", "at", "to", "for", "of", "with", "by",
            "from", "up", "about", "into", "through", "after", "before", "is", "are", "was",
            "were", "be", "been", "being", "have", "has", "had", "do", "does", "did", "can",
            "could", "will", "would", "shall", "should", "may", "might", "must", "how", "what",
            "why", "when", "where", "who", "which", "this", "that", "these", "those", "it",
            "its", "you", "your", "we", "our", "they", "their", "my", "mine", "all", "any",
            "both", "each", "few", "more", "most", "other", "some", "such", "no", "nor", "not",
            "only", "own", "same", "so", "than", "too", "very", "just", "now", "video", "audio",
            "official", "music", "lyrics", "lyric", "full", "hd", "episode", "season", "part",
            "live", "stream", "trailer", "teaser", "remix", "highlights", "review", "reaction",
            "react", "first", "time", "watch", "watching", "shorts", "vs"
        )
    }
}
