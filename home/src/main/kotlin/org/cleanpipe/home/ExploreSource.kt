package org.cleanpipe.home

import org.cleanpipe.ui.VideoItem

/** One list Explore can show, such as Trending or Live. */
data class ExploreKiosk(val id: String, val label: String)

/** Where Explore gets its lists from. */
interface ExploreSource {
    /** The lists to choose from, the default one first. */
    val kiosks: List<ExploreKiosk>

    /** The videos of the list [kioskId]. Throws when the service can't provide it. */
    suspend fun load(kioskId: String): List<VideoItem>
}
