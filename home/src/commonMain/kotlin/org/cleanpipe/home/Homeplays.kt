package org.cleanpipe.home

import androidx.compose.runtime.Immutable
import java.time.Instant
import org.cleanpipe.ui.VideoItem

/** One topic chosen in the Homeplays survey. IDs are stable; labels may be translated. */
@Immutable
data class HomeplaysSelection(
    val broadId: String,
    /** Empty means every area of [broadId]. */
    val areaIds: Set<String> = emptySet(),
    /** The chosen topics of each area; an area missing here means all of its topics. */
    val topics: Map<String, Set<String>> = emptyMap(),
    /** A sanitized search phrase the user typed instead of picking a topic. */
    val customPhrase: String? = null
)

/** The Homeplays choices of this device. */
@Immutable
data class HomeplaysSettings(
    val enabled: Boolean = false,
    val adaptive: Boolean = true,
    val selections: List<HomeplaysSelection> = emptyList(),
    /** The old "Show subscriptions on Home" setting, kept only to explain the change. */
    val legacySubscriptionsOnHome: Boolean = false,
    val legacyNoticeDismissed: Boolean = false
) {
    val configured: Boolean get() = selections.isNotEmpty()
}

/** A page of one Homeplays search, and whether the service has a page after it. */
data class HomeplaysPage(
    val videos: List<VideoItem>,
    val hasMore: Boolean,
    val filteredOutCount: Int = 0
)

/** Where Homeplays gets videos from. Implemented by the app with the extractor. */
interface HomeplaysSource {
    /** The first page of the search [query]. Throws when the service can't provide it. */
    suspend fun load(query: String): HomeplaysPage

    /**
     * The page which follows the last one given for [query]. Throws when the service can't
     * provide it, and gives no videos when there is no page after the last one.
     */
    suspend fun loadMore(query: String): HomeplaysPage
}

/** Videos saved from the last successful Homeplays load, for offline and instant starts. */
data class HomeplaysCache(
    val videos: List<VideoItem>,
    val savedAt: Instant,
    /** Which choices produced [videos]; a different selection must not show them. */
    val key: String
)

/**
 * Expands a selection into the search phrases it stands for. Custom phrases are used as typed;
 * all phrases are plain text handed to the service's search.
 */
fun HomeplaysSelection.queries(): List<String> {
    val broad = HomeplaysTopics.byId(broadId) ?: return listOfNotNull(customPhrase)
    val phrases = LinkedHashSet<String>()
    customPhrase?.takeIf { it.isNotBlank() }?.let(phrases::add)
    if (areaIds.isEmpty()) {
        phrases += broad.queries
    } else {
        for (areaId in areaIds) {
            val area = broad.areas.firstOrNull { it.id == areaId } ?: continue
            val chosenTopics = topics[areaId].orEmpty()
            if (chosenTopics.isEmpty()) {
                phrases += area.queries
            } else {
                for (topicId in chosenTopics) {
                    phrases += area.topics.firstOrNull { it.id == topicId }?.queries.orEmpty()
                }
            }
        }
    }
    if (phrases.isEmpty()) phrases += broad.queries
    return phrases.toList()
}

/** A stable key for the cache: two devices with the same choices show the same saved feed. */
fun List<HomeplaysSelection>.cacheKey(): String = joinToString("|") { selection ->
    buildString {
        append(selection.broadId)
        append(':')
        append(selection.areaIds.sorted().joinToString(","))
        append(':')
        append(selection.topics.toSortedMap().entries.joinToString(",") { (area, topics) ->
            area + "=" + topics.sorted().joinToString(";")
        })
        append(':')
        append(selection.customPhrase.orEmpty())
    }
}

/** A stable key combining self-selected topics, adaptive watch queries, and country settings. */
fun cacheKey(
    selections: List<HomeplaysSelection>,
    adaptiveQueries: List<String> = emptyList(),
    countryKey: String = ""
): String = buildString {
    if (countryKey.isNotEmpty()) {
        append("country:")
        append(countryKey)
        append('|')
    }
    if (adaptiveQueries.isNotEmpty()) {
        append("adaptive:")
        append(adaptiveQueries.sorted().joinToString(","))
        append('|')
    }
    append(selections.cacheKey())
}

/** The labels of a selection, for the review screen: the broad interest first. */
fun HomeplaysSelection.labels(): List<String> {
    val broad = HomeplaysTopics.byId(broadId)
    if (broad == null) {
        return listOfNotNull(customPhrase?.takeIf { it.isNotBlank() })
    }
    if (areaIds.isEmpty()) {
        return listOf(broad.label) + listOfNotNull(customPhrase?.takeIf { it.isNotBlank() })
    }
    val labels = mutableListOf(broad.label)
    for (areaId in areaIds) {
        val area = broad.areas.firstOrNull { it.id == areaId } ?: continue
        val chosen = topics[areaId].orEmpty()
        if (chosen.isEmpty()) {
            labels += area.label
        } else {
            for (topicId in chosen) {
                val topic = area.topics.firstOrNull { it.id == topicId } ?: continue
                labels += area.label + " · " + topic.label
            }
        }
    }
    customPhrase?.takeIf { it.isNotBlank() }?.let(labels::add)
    return labels.ifEmpty { listOf(broad.label) }
}

/** The phrase of a topic is plain text; trim it, drop control characters and cut it short. */
fun cleanHomeplaysPhrase(text: String): String = text
    .filterNot { it.isISOControl() }
    .replace(WHITESPACE, " ")
    .trim()
    .take(MAX_PHRASE_LENGTH)

const val MAX_PHRASE_LENGTH = 60

private val WHITESPACE = Regex("\\s+")
