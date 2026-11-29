package org.cleanpipe.subscriptions

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.Flow
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.feed.SubscriptionFeed
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformContext
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.theme.UiTheme

/** A channel the user follows. */
@Immutable
data class Channel(
    /** The app's own id for the channel; groups refer to it. */
    val id: Long,
    val serviceId: Int,
    val url: String,
    val name: String,
    val avatarUrl: String?,
    /** Negative when unknown. */
    val subscriberCount: Long,
    /** Whether the user wants to be told about its new videos. */
    val notify: Boolean
)

/** A named set of channels, so a long list can be narrowed down. */
@Immutable
data class ChannelGroup(val id: Long, val name: String, val channelIds: Set<Long>)

/** What came of following a channel from its address. */
sealed interface FollowResult {
    data class Added(val channelName: String) : FollowResult

    data class AlreadyFollowing(val channelName: String) : FollowResult

    /** The text is not the address of a channel. */
    data object NotAChannel : FollowResult

    /** The address looked right, but the channel could not be loaded. */
    data object Failed : FollowResult
}

/** The kinds of file channels can be brought in from. */
enum class ImportSource {
    /** The subscriptions file of a Google account export. */
    YOUTUBE_EXPORT,

    /** A file written by [SubscriptionsHost.exportChannels]. */
    BACKUP
}

/**
 * Everything the Subscriptions tab needs from the app it lives in. The screens never touch app
 * classes directly; the app implements this on top of its own storage, feed and navigation.
 */
interface SubscriptionsHost {
    val context: PlatformContext
    val theme: UiTheme
    val videoActions: VideoActions
    val feed: SubscriptionFeed

    /** The followed channels sorted by name, and again whenever they change. */
    val channels: Flow<List<Channel>>

    /** The user's groups in the order they made them, and again whenever they change. */
    val groups: Flow<List<ChannelGroup>>

    suspend fun setNotifications(channel: Channel, enabled: Boolean)

    suspend fun unsubscribe(channel: Channel)

    /** Makes the group [groupId] (a new one when it is null) hold exactly [channelIds]. */
    suspend fun saveGroup(groupId: Long?, name: String, channelIds: Set<Long>)

    suspend fun deleteGroup(groupId: Long)

    /** Follows the channel at [address] (a link or an @handle). */
    suspend fun follow(address: String): FollowResult

    /** Adds the channels of the file at [fileUri]; it carries on in the background. */
    fun importChannels(source: ImportSource, fileUri: String)

    /** Writes the channels and groups to the file at [fileUri]; it carries on in the background. */
    fun exportChannels(fileUri: String)

    /** A file name to suggest for [exportChannels]. */
    fun exportFileName(): String

    fun openChannel(activity: PlatformActivity, channel: Channel)

    fun openSearch(activity: PlatformActivity)

    /** Switches to the Explore tab. */
    fun openExplore(activity: PlatformActivity)

    /** Shows [screen] on top of the current one; Back returns. */
    fun showScreen(activity: PlatformActivity, screen: PlatformFragment)
}
