package org.cleanpipe.home

import androidx.compose.runtime.Immutable
import org.cleanpipe.ui.VideoItem

/** What a list of Explore holds. */
enum class ExploreKioskKind { VIDEOS, CHANNELS }

/** One list Explore can show, such as Trending or Live, or the channels it suggests. */
data class ExploreKiosk(val id: String, val label: String, val kind: ExploreKioskKind = ExploreKioskKind.VIDEOS)

/** A channel Explore suggests to follow. */
@Immutable
data class ExploreChannel(
    val serviceId: Int,
    val url: String,
    val name: String,
    val avatarUrl: String?,
    /** Negative when the service does not say. */
    val subscriberCount: Long,
    val isVerified: Boolean
)

/** The channels of one category, such as Music or Gaming. */
@Immutable
data class ExploreChannelGroup(val title: String, val channels: List<ExploreChannel>)

/** A page of the videos of a list, and whether there is a page after it. */
data class ExplorePage(val videos: List<VideoItem>, val hasMore: Boolean)

/** Where Explore gets its lists from. */
interface ExploreSource {
    /** The lists to choose from, the default one first. */
    val kiosks: List<ExploreKiosk>

    /** The first page of the videos of the list [kioskId]. Throws when the service can't provide it. */
    suspend fun load(kioskId: String): ExplorePage

    /**
     * The page which follows the last one given for the list [kioskId]. Throws when the service can't
     * provide it, and gives no videos when there is no page after the last one.
     */
    suspend fun loadMore(kioskId: String): ExplorePage

    /** The channels of the list [kioskId], which is one of the kind [ExploreKioskKind.CHANNELS]. */
    suspend fun loadChannels(kioskId: String): List<ExploreChannelGroup>
}
