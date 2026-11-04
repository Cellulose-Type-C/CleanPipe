package org.schabi.newpipe.channelpage

import android.app.Activity
import android.content.Context
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.reactive.asFlow
import kotlinx.coroutines.rx3.await
import kotlinx.coroutines.withContext
import org.cleanpipe.channel.ChannelAboutDetails
import org.cleanpipe.channel.ChannelHost
import org.cleanpipe.channel.ChannelLink
import org.cleanpipe.channel.ChannelProfile
import org.cleanpipe.channel.ChannelSort
import org.cleanpipe.channel.ChannelTab
import org.cleanpipe.channel.ChannelTabKind
import org.cleanpipe.channel.ChannelTabPage
import org.cleanpipe.channel.Follow
import org.cleanpipe.channel.GroupChoice
import org.cleanpipe.channel.PlaylistItem
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.theme.UiTheme
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.database.subscription.NotificationMode
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeChannelTabLinkHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.local.feed.FeedDatabaseManager
import org.schabi.newpipe.local.subscription.SubscriptionManager
import org.schabi.newpipe.newui.toVideoItem
import org.schabi.newpipe.newui.uiTheme
import org.schabi.newpipe.newui.watchedFraction
import org.schabi.newpipe.subscriptionspage.setChannelNotifications
import org.schabi.newpipe.util.ChannelTabHelper
import org.schabi.newpipe.util.ExtractorHelper
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.util.awaitOnIo
import org.schabi.newpipe.util.image.ImageStrategy

/** Plugs the extractor, the subscriptions and the old playlist page into the new channel page. */
class AppChannelHost(
    context: Context,
    override val videoActions: VideoActions
) : ChannelHost {
    private val app = context.applicationContext
    private val database by lazy { NewPipeDatabase.getInstance(app) }
    private val subscriptions by lazy { SubscriptionManager(app) }
    private val feedDatabase by lazy { FeedDatabaseManager(app) }

    override val theme: UiTheme
        get() = uiTheme(app)

    override suspend fun load(serviceId: Int, url: String): ChannelProfile = ExtractorHelper.getChannelInfo(serviceId, url, false).awaitOnIo().toProfile()

    override suspend fun loadTab(serviceId: Int, tab: ChannelTab, sort: ChannelSort, after: Any?): ChannelTabPage {
        val handler = (tab.handle as ListLinkHandler).sortedAs(sort)
        val (items, next) = if (after == null) {
            val info = ExtractorHelper.getChannelTab(serviceId, handler, false).awaitOnIo()
            info.relatedItems to info.nextPage
        } else {
            val page = ExtractorHelper.getMoreChannelTabItems(serviceId, handler, after as org.schabi.newpipe.extractor.Page).awaitOnIo()
            page.items to page.nextPage
        }
        return items.toTabPage(next)
    }

    override suspend fun loadAbout(serviceId: Int, url: String): ChannelAboutDetails? = withContext(Dispatchers.IO) {
        ChannelInfo.getAbout(NewPipe.getService(serviceId), url)?.let { about ->
            ChannelAboutDetails(
                country = about.country(),
                joined = about.joinedDateText(),
                viewCount = about.viewCount(),
                videoCount = about.videoCount(),
                links = about.links().map { ChannelLink(it.title(), it.url()) }
            )
        }
    }

    override suspend fun search(serviceId: Int, url: String, query: String, after: Any?): ChannelTabPage {
        val service = NewPipe.getService(serviceId)
        val channelId = withContext(Dispatchers.IO) { service.channelLHFactory.fromUrl(url).id }
        val handler = service.channelTabLHFactory.fromQuery(channelId, listOf(YoutubeChannelTabLinkHandlerFactory.SEARCH_TAB), query)
        val (items, next) = if (after == null) {
            val info = ExtractorHelper.getChannelTab(serviceId, handler, false).awaitOnIo()
            info.relatedItems to info.nextPage
        } else {
            val page = ExtractorHelper.getMoreChannelTabItems(serviceId, handler, after as org.schabi.newpipe.extractor.Page).awaitOnIo()
            page.items to page.nextPage
        }
        return items.toTabPage(next)
    }

    /** The handler of the same list in the order [sort], where the service has the order. */
    private fun ListLinkHandler.sortedAs(sort: ChannelSort): ListLinkHandler {
        if (sort == ChannelSort.LATEST) return this
        val name = contentFilters.firstOrNull() ?: return this
        val order = when (sort) {
            ChannelSort.POPULAR -> YoutubeChannelTabLinkHandlerFactory.SORT_POPULAR
            ChannelSort.OLDEST -> YoutubeChannelTabLinkHandlerFactory.SORT_OLDEST
            ChannelSort.LATEST -> return this
        }
        // A list which was already fetched with the channel is only in its default order, so the
        // sorted one is asked for as a list of its own
        return YoutubeChannelTabLinkHandlerFactory.getInstance().fromQuery(id, listOf(name), order)
    }

    private suspend fun List<InfoItem>.toTabPage(next: org.schabi.newpipe.extractor.Page?): ChannelTabPage = ChannelTabPage(
        videos = withContext(Dispatchers.IO) { withProgress(filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }) },
        playlists = filterIsInstance<PlaylistInfoItem>().map { it.toPlaylistItem() },
        next = next
    )

    override fun follow(serviceId: Int, url: String): Flow<Follow?> = database.subscriptionDAO().getSubscriptionFlowable(serviceId, url).asFlow()
        .map { rows -> rows.firstOrNull()?.let { Follow(notify = it.notificationMode != NotificationMode.DISABLED) } }
        .flowOn(Dispatchers.IO)

    override suspend fun subscribe(serviceId: Int, url: String, notify: Boolean) {
        val info = ExtractorHelper.getChannelInfo(serviceId, url, false).awaitOnIo()
        withContext(Dispatchers.IO) { subscriptions.upsertAll(listOf(info to null)) }
        if (notify) subscriptions.setChannelNotifications(app, serviceId, info.url, true)
    }

    override suspend fun unsubscribe(serviceId: Int, url: String) {
        subscriptions.deleteSubscription(serviceId, url).await()
    }

    override suspend fun setNotifications(serviceId: Int, url: String, enabled: Boolean) {
        subscriptions.setChannelNotifications(app, serviceId, url, enabled)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun groups(serviceId: Int, url: String): Flow<List<GroupChoice>> {
        val groupTable = database.feedGroupDAO()
        return database.subscriptionDAO().getSubscriptionFlowable(serviceId, url).asFlow()
            .flatMapLatest { rows ->
                val subscriptionId = rows.firstOrNull()?.uid
                if (subscriptionId == null) {
                    flowOf(emptyList())
                } else {
                    groupTable.getAll().asFlow().flatMapLatest { groups ->
                        if (groups.isEmpty()) {
                            flowOf(emptyList())
                        } else {
                            combine(
                                groups.map { group ->
                                    groupTable.getSubscriptionIdsFor(group.uid).asFlow()
                                        .map { members -> GroupChoice(group.uid, group.name, subscriptionId in members) }
                                }
                            ) { it.toList() }
                        }
                    }
                }
            }
            .flowOn(Dispatchers.IO)
    }

    override suspend fun setInGroup(serviceId: Int, url: String, groupId: Long, isMember: Boolean) {
        val subscriptionId = withContext(Dispatchers.IO) {
            database.subscriptionDAO().getSubscription(serviceId, url).blockingGet()?.uid
        } ?: return
        val members = database.feedGroupDAO().getSubscriptionIdsFor(groupId).asFlow().first().toMutableSet()
        if (isMember) members += subscriptionId else members -= subscriptionId
        feedDatabase.updateSubscriptionsForGroup(groupId, members.toList()).await()
    }

    override fun openPlaylist(activity: Activity, playlist: PlaylistItem) {
        val fragmentActivity = activity as? FragmentActivity ?: return
        NavigationHelper.openPlaylistFragment(fragmentActivity.supportFragmentManager, playlist.serviceId, playlist.url, playlist.name)
    }

    private fun ChannelInfo.toProfile(): ChannelProfile {
        val preferences = PreferenceManager.getDefaultSharedPreferences(app)
        val lists = tabs.mapNotNull { handler ->
            val name = handler.contentFilters.firstOrNull() ?: return@mapNotNull null
            val kind = when (name) {
                ChannelTabs.VIDEOS -> ChannelTabKind.VIDEOS
                ChannelTabs.SHORTS -> ChannelTabKind.SHORTS
                ChannelTabs.LIVESTREAMS -> ChannelTabKind.LIVE
                ChannelTabs.PLAYLISTS -> ChannelTabKind.PLAYLISTS
                else -> return@mapNotNull null
            }
            // The user can hide tabs in the settings.
            ChannelTab(kind, handler).takeIf { ChannelTabHelper.showChannelTab(app, preferences, name) }
        }
        val about = ChannelTab(ChannelTabKind.ABOUT, null)
            .takeIf { ChannelTabHelper.showChannelTab(app, preferences, R.string.show_channel_tabs_about) }
        return ChannelProfile(
            serviceId = serviceId,
            url = url,
            name = name,
            avatarUrl = ImageStrategy.imageListToDbUrl(avatars),
            bannerUrl = ImageStrategy.imageListToDbUrl(banners),
            subscriberCount = subscriberCount,
            description = description.orEmpty(),
            isVerified = isVerified,
            tags = tags,
            tabs = lists + listOfNotNull(about),
            handle = handle,
            videoCount = videoCount
        )
    }

    private fun InfoItem.toPlaylistItem(): PlaylistItem {
        val streamCount = (this as? PlaylistInfoItem)?.streamCount ?: -1
        return PlaylistItem(serviceId, url, name, ImageStrategy.imageListToDbUrl(thumbnails), streamCount)
    }

    /** Marks how far the user got in the videos they have watched before. */
    private fun withProgress(videos: List<VideoItem>): List<VideoItem> {
        if (videos.isEmpty()) return videos
        val streamIds = HashMap<String, Long>()
        for (video in videos) {
            val stream = database.streamDAO().getStream(video.serviceId.toLong(), video.url).blockingFirst().firstOrNull()
            if (stream != null) streamIds[video.url] = stream.uid
        }
        if (streamIds.isEmpty()) return videos
        val progress = database.streamStateDAO().getStates(streamIds.values.toList()).associate { it.streamUid to it.progressMillis }
        return videos.map { video ->
            val millis = streamIds[video.url]?.let(progress::get)
            if (millis == null) {
                video
            } else {
                video.copy(
                    progress = watchedFraction(millis, video.durationSeconds),
                    playbackPositionSeconds = if (millis > 0) maxOf(1L, millis / 1000L) else 0L
                )
            }
        }
    }
}
