package org.cleanpipe.channel

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.Flow
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.theme.UiTheme

/** The lists a channel page can show. About is always there and needs no list of its own. */
enum class ChannelTabKind { VIDEOS, SHORTS, LIVE, PLAYLISTS, ABOUT }

/** One list of a channel. [handle] is the host's own way to load it again. */
class ChannelTab(val kind: ChannelTabKind, val handle: Any?)

/** The order of a channel's videos, shorts and live streams. */
enum class ChannelSort { LATEST, POPULAR, OLDEST }

/** What a channel is, as the header and the About tab show it. */
@Immutable
data class ChannelProfile(
    val serviceId: Int,
    val url: String,
    val name: String,
    val avatarUrl: String?,
    val bannerUrl: String?,
    /** Negative when the service does not say. */
    val subscriberCount: Long,
    val description: String,
    val isVerified: Boolean,
    val tags: List<String>,
    /** The lists to show, in order. [ChannelTabKind.ABOUT] is in it when About should be shown. */
    val tabs: List<ChannelTab>,
    /** The channel's name people look for, with its @, or null when it has none. */
    val handle: String? = null,
    /** Negative when the service does not say. It can be rounded. */
    val videoCount: Long = -1
)

/** A link a channel shows in its About, such as its other websites. */
@Immutable
data class ChannelLink(val title: String, val url: String)

/** What a channel's About tells beyond [ChannelProfile]. Negative counts and null texts are not known. */
@Immutable
data class ChannelAboutDetails(
    val country: String?,
    /** When the channel was created, worded as the service words it, such as "Joined Feb 19, 2012". */
    val joined: String?,
    val viewCount: Long,
    /** The exact number of videos. */
    val videoCount: Long,
    val links: List<ChannelLink>
)

/** A playlist a channel made. */
@Immutable
data class PlaylistItem(
    val serviceId: Int,
    val url: String,
    val name: String,
    val thumbnailUrl: String?,
    /** Negative when unknown. */
    val videoCount: Long
)

/** One page of a channel's list. Videos fill the video tabs, playlists the Playlists tab. */
class ChannelTabPage(
    val videos: List<VideoItem> = emptyList(),
    val playlists: List<PlaylistItem> = emptyList(),
    /** What to hand back to [ChannelHost.loadTab] for the page after this one; null at the end. */
    val next: Any? = null
)

/** The user's subscription to the channel. */
@Immutable
data class Follow(val notify: Boolean)

/** A group of subscriptions the channel can be put in. */
@Immutable
data class GroupChoice(val id: Long, val name: String, val isMember: Boolean)

/**
 * Everything the channel page needs from the app it lives in. The screens never touch app classes
 * directly; the app implements this on top of its extractor, subscriptions and navigation.
 */
interface ChannelHost {
    val theme: UiTheme
    val videoActions: VideoActions

    /**
     * Loads the channel at [url]. Throws when it can't be loaded. The [ChannelProfile.url] it comes
     * back with is the one subscriptions are stored under.
     */
    suspend fun load(serviceId: Int, url: String): ChannelProfile

    /**
     * Loads a page of [tab] in the order [sort]: the first one when [after] is null, otherwise the
     * one after it. Only the videos, shorts and live lists have an order; the others ignore it.
     */
    suspend fun loadTab(serviceId: Int, tab: ChannelTab, sort: ChannelSort, after: Any?): ChannelTabPage

    /** What the About of the channel tells, or null when the service has nothing more than the profile. */
    suspend fun loadAbout(serviceId: Int, url: String): ChannelAboutDetails?

    /**
     * The videos and playlists of the channel which match [query]: the first page when [after] is
     * null, otherwise the one after it.
     */
    suspend fun search(serviceId: Int, url: String, query: String, after: Any?): ChannelTabPage

    /** The user's subscription to the channel, null while there is none. */
    fun follow(serviceId: Int, url: String): Flow<Follow?>

    suspend fun subscribe(serviceId: Int, url: String, notify: Boolean)

    suspend fun unsubscribe(serviceId: Int, url: String)

    suspend fun setNotifications(serviceId: Int, url: String, enabled: Boolean)

    /** The groups the user made, and whether the channel is in each. Empty without a subscription. */
    fun groups(serviceId: Int, url: String): Flow<List<GroupChoice>>

    suspend fun setInGroup(serviceId: Int, url: String, groupId: Long, isMember: Boolean)

    fun openPlaylist(activity: PlatformActivity, playlist: PlaylistItem)
}
