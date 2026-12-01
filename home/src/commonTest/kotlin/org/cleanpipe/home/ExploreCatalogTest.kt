package org.cleanpipe.home

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.cleanpipe.extractor.stream.StreamType
import org.cleanpipe.ui.VideoItem

class ExploreCatalogTest {
    private fun video(
        url: String = "https://www.youtube.com/watch?v=abc123",
        title: String = "Calm Conversation Episode 1",
        durationSeconds: Long = 1800L,
        streamType: StreamType = StreamType.VIDEO_STREAM,
        isShort: Boolean = false
    ) = VideoItem(
        serviceId = 0,
        url = url,
        title = title,
        channelName = "Example Channel",
        durationSeconds = durationSeconds,
        streamType = streamType,
        isShort = isShort
    )

    @Test
    fun `kiosks expose curated SFW categories without algorithmic hype or gaming tabs`() {
        val ids = ExploreCatalog.kiosks.map { it.id }
        assertEquals(
            listOf(
                ExploreCatalog.PODCASTS_ID,
                ExploreCatalog.NEWS_ID,
                ExploreCatalog.TRAVEL_ID,
                ExploreCatalog.LOFI_ID,
                ExploreCatalog.DOCUMENTARIES_ID,
                ExploreCatalog.CHANNELS_ID
            ),
            ids
        )
        assertEquals(ExploreCatalog.PODCASTS_ID, ExploreCatalog.defaultCategoryId)

        val bannedIds = setOf(
            "hype",
            "shorts",
            "trending_gaming",
            "trending_movies_and_shows",
            "topic_fashion_and_beauty",
            "topic_sports"
        )
        assertTrue(ids.none { it in bannedIds })
        assertFalse(ExploreCatalog.categoryFor(ExploreCatalog.LOFI_ID)?.countryScopedSearch ?: true)
        assertTrue(ExploreCatalog.categoryFor(ExploreCatalog.TRAVEL_ID)?.countryScopedSearch ?: false)
    }

    @Test
    fun `filterVideos rejects shorts and clips shorter than category threshold`() {
        val shortFlagged = video(url = "https://www.youtube.com/watch?v=s1", isShort = true)
        val shortUrl = video(url = "https://www.youtube.com/shorts/s2")
        val tooShort = video(url = "https://www.youtube.com/watch?v=s3", durationSeconds = 45L)
        val validTravel = video(url = "https://www.youtube.com/watch?v=v1", title = "Kyoto Autumn Walk 4K", durationSeconds = 600L)
        val unknownDuration = video(url = "https://www.youtube.com/watch?v=v2", title = "Alpine Train Journey", durationSeconds = -1L)
        val liveLofi = video(
            url = "https://www.youtube.com/watch?v=live1",
            title = "lofi hip hop radio - beats to study to",
            durationSeconds = 0L,
            streamType = StreamType.LIVE_STREAM
        )

        val filteredTravel = ExploreCatalog.filterVideos(
            ExploreCatalog.TRAVEL_ID,
            listOf(shortFlagged, shortUrl, tooShort, validTravel, unknownDuration)
        )
        assertEquals(listOf(validTravel, unknownDuration), filteredTravel)

        val filteredLofi = ExploreCatalog.filterVideos(ExploreCatalog.LOFI_ID, listOf(liveLofi))
        assertEquals(listOf(liveLofi), filteredLofi)
    }

    @Test
    fun `filterVideos removes nsfw and shorts hashtag titles while preserving clean titles`() {
        val clean = video(url = "https://www.youtube.com/watch?v=ok", title = "Deep Space Documentary", durationSeconds = 1200L)
        val blockedNsfw = video(url = "https://www.youtube.com/watch?v=bad1", title = "NSFW Podcast Highlights", durationSeconds = 1200L)
        val blockedShortsTag = video(url = "https://www.youtube.com/watch?v=bad2", title = "Quick clip #shorts", durationSeconds = 1200L)
        val blockedAdult = video(url = "https://www.youtube.com/watch?v=bad3", title = "Late night 18+ uncut", durationSeconds = 1200L)

        val result = ExploreCatalog.filterVideos(
            ExploreCatalog.DOCUMENTARIES_ID,
            listOf(clean, blockedNsfw, blockedShortsTag, blockedAdult)
        )
        assertEquals(listOf(clean), result)
    }

    @Test
    fun `isCleanChannelShelf excludes gaming fashion movies sports and trending shelves`() {
        assertTrue(ExploreCatalog.isCleanChannelShelf("Podcasts"))
        assertTrue(ExploreCatalog.isCleanChannelShelf("News"))
        assertTrue(ExploreCatalog.isCleanChannelShelf("Learning & Science"))

        assertFalse(ExploreCatalog.isCleanChannelShelf("Gaming"))
        assertFalse(ExploreCatalog.isCleanChannelShelf("Fashion & Beauty"))
        assertFalse(ExploreCatalog.isCleanChannelShelf("Movies & Shows"))
        assertFalse(ExploreCatalog.isCleanChannelShelf("Sports"))
        assertFalse(ExploreCatalog.isCleanChannelShelf("Trending Now"))
        assertFalse(ExploreCatalog.isCleanChannelShelf("Shorts"))
    }
}
