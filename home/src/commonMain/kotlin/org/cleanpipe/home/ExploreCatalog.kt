package org.cleanpipe.home

import org.cleanpipe.ui.VideoItem

/**
 * Curated, SFW Explore categories that replace algorithmic Hype, Shorts, and viral trending feeds
 * with calm, intentional discovery topics.
 */
object ExploreCatalog {
    const val PODCASTS_ID = "podcasts"
    const val NEWS_ID = "news"
    const val TRAVEL_ID = "travel"
    const val LOFI_ID = "lofi"
    const val DOCUMENTARIES_ID = "documentaries"
    const val CHANNELS_ID = "channels"

    const val EXTRACTOR_PODCASTS_KIOSK_ID = "trending_podcasts_episodes"
    const val EXTRACTOR_NEWS_KIOSK_ID = "topic_news"

    data class CategorySpec(
        val id: String,
        val defaultLabel: String,
        val kind: ExploreKioskKind = ExploreKioskKind.VIDEOS,
        val extractorKioskId: String? = null,
        val searchQueries: List<String> = emptyList(),
        val minDurationSeconds: Long = 0L,
        val countryScopedSearch: Boolean = true
    )

    val categories: List<CategorySpec> = listOf(
        CategorySpec(
            id = PODCASTS_ID,
            defaultLabel = "Podcasts",
            extractorKioskId = EXTRACTOR_PODCASTS_KIOSK_ID,
            searchQueries = listOf("podcast full episode", "long form interview podcast"),
            minDurationSeconds = 120L,
            countryScopedSearch = true
        ),
        CategorySpec(
            id = NEWS_ID,
            defaultLabel = "News",
            extractorKioskId = EXTRACTOR_NEWS_KIOSK_ID,
            searchQueries = listOf("world news report", "news analysis documentary"),
            minDurationSeconds = 60L,
            countryScopedSearch = true
        ),
        CategorySpec(
            id = TRAVEL_ID,
            defaultLabel = "Travel",
            searchQueries = listOf("4k travel documentary", "slow travel walking tour", "scenic travel film"),
            minDurationSeconds = 180L,
            countryScopedSearch = true
        ),
        CategorySpec(
            id = LOFI_ID,
            defaultLabel = "Lofi & Focus",
            searchQueries = listOf("lofi hip hop study beats", "chillhop instrumental mix", "ambient focus music"),
            minDurationSeconds = 120L,
            countryScopedSearch = false
        ),
        CategorySpec(
            id = DOCUMENTARIES_ID,
            defaultLabel = "Documentaries",
            searchQueries = listOf("full documentary film", "science history documentary"),
            minDurationSeconds = 300L,
            countryScopedSearch = true
        ),
        CategorySpec(
            id = CHANNELS_ID,
            defaultLabel = "Channels",
            kind = ExploreKioskKind.CHANNELS
        )
    )

    val kiosks: List<ExploreKiosk> = categories.map { ExploreKiosk(it.id, it.defaultLabel, it.kind) }

    val defaultCategoryId: String = PODCASTS_ID

    val cleanChannelFallbackQueries: List<String> = listOf(
        "podcast channel",
        "travel documentary",
        "lofi chillhop",
        "science documentary"
    )

    fun categoryFor(id: String): CategorySpec? = categories.firstOrNull { it.id == id }

    fun filterVideos(categoryId: String, videos: List<VideoItem>): List<VideoItem> {
        val minDuration = categoryFor(categoryId)?.minDurationSeconds ?: 0L
        return videos.filter { video -> isEligibleVideo(video, minDuration) }
    }

    fun isEligibleVideo(video: VideoItem, minDurationSeconds: Long): Boolean {
        if (video.isShort || video.url.contains("/shorts/", ignoreCase = true)) {
            return false
        }
        if (!video.isLive && minDurationSeconds > 0L && video.durationSeconds in 1 until minDurationSeconds) {
            return false
        }
        if (BLOCKED_TITLE_REGEX.containsMatchIn(video.title)) {
            return false
        }
        return true
    }

    fun isCleanChannelShelf(title: String): Boolean = !EXCLUDED_CHANNEL_SHELF_REGEX.containsMatchIn(title)

    private val BLOCKED_TITLE_REGEX = Regex(
        pattern = """(?i)(?:^|\b)(?:nsfw|onlyfans|gone\s+sexual|uncensored|porn|hentai)(?:\b|$)|(?:^|\W)18\+(?:\W|$)|#shorts\b"""
    )

    private val EXCLUDED_CHANNEL_SHELF_REGEX = Regex(
        pattern = """(?i)\b(?:gaming|fashion|beauty|movies|trailers|shorts|hype|sports|trending)\b"""
    )
}
