package org.cleanpipe.desktop.hosts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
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
import org.cleanpipe.desktop.data.DesktopDatabase
import org.cleanpipe.desktop.data.DesktopMetadataCache
import org.cleanpipe.desktop.data.DesktopSettingsStore
import org.cleanpipe.desktop.data.toVideoItem
import org.cleanpipe.desktop.data.withDatabaseProgress
import org.cleanpipe.desktop.ui.DesktopNavigator
import org.cleanpipe.desktop.ui.DesktopRoute
import org.cleanpipe.ui.VideoActions
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.theme.UiTheme
import org.cleanpipe.videopage.data.Images
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeChannelTabLinkHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfoItem

internal class DesktopChannelHost(
    private val settings: DesktopSettingsStore,
    private val db: DesktopDatabase,
    private val metadata: DesktopMetadataCache,
    override val videoActions: VideoActions,
    private val navigator: DesktopNavigator
) : ChannelHost {

    override val theme: UiTheme get() = settings.uiTheme

    override suspend fun load(serviceId: Int, url: String): ChannelProfile {
        val info = metadata.getChannelInfo(serviceId, url)
        val lists = info.tabs.mapNotNull { handler ->
            val filter = handler.contentFilters.firstOrNull() ?: return@mapNotNull null
            val kind = when (filter) {
                ChannelTabs.VIDEOS -> ChannelTabKind.VIDEOS
                ChannelTabs.SHORTS -> ChannelTabKind.SHORTS
                ChannelTabs.LIVESTREAMS -> ChannelTabKind.LIVE
                ChannelTabs.PLAYLISTS -> ChannelTabKind.PLAYLISTS
                else -> return@mapNotNull null
            }
            ChannelTab(kind, handler)
        }
        return ChannelProfile(
            serviceId = info.serviceId,
            url = info.url,
            name = info.name,
            avatarUrl = Images.best(info.avatars) ?: Images.small(info.avatars),
            bannerUrl = Images.best(info.banners),
            subscriberCount = info.subscriberCount,
            description = info.description.orEmpty(),
            isVerified = info.isVerified,
            tags = info.tags,
            tabs = lists + ChannelTab(ChannelTabKind.ABOUT, null),
            handle = info.handle,
            videoCount = info.videoCount
        )
    }

    override suspend fun loadTab(
        serviceId: Int,
        tab: ChannelTab,
        sort: ChannelSort,
        after: Any?
    ): ChannelTabPage = withContext(Dispatchers.IO) {
        val service = NewPipe.getService(serviceId)
        val handler = (tab.handle as ListLinkHandler).sortedAs(sort)
        val (items, next) = if (after == null) {
            val info = ChannelTabInfo.getInfo(service, handler)
            info.relatedItems to info.nextPage
        } else {
            val page = ChannelTabInfo.getMoreItems(service, handler, after as Page)
            page.items to page.nextPage
        }
        toTabPage(items, next)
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

    override suspend fun search(serviceId: Int, url: String, query: String, after: Any?): ChannelTabPage =
        withContext(Dispatchers.IO) {
            val service = NewPipe.getService(serviceId)
            val channelId = service.channelLHFactory.fromUrl(url).id
            val handler = service.channelTabLHFactory.fromQuery(
                channelId,
                listOf(YoutubeChannelTabLinkHandlerFactory.SEARCH_TAB),
                query
            )
            val (items, next) = if (after == null) {
                val info = ChannelTabInfo.getInfo(service, handler)
                info.relatedItems to info.nextPage
            } else {
                val page = ChannelTabInfo.getMoreItems(service, handler, after as Page)
                page.items to page.nextPage
            }
            toTabPage(items, next)
        }

    override fun follow(serviceId: Int, url: String): Flow<Follow?> = db.observeFollow(serviceId, url)

    override suspend fun subscribe(serviceId: Int, url: String, notify: Boolean) = withContext(Dispatchers.IO) {
        val info = metadata.getChannelInfo(serviceId, url)
        db.subscribeFromChannelInfo(info, notify)
        Unit
    }

    override suspend fun unsubscribe(serviceId: Int, url: String) = withContext(Dispatchers.IO) {
        db.unsubscribe(serviceId, url)
    }

    override suspend fun setNotifications(serviceId: Int, url: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        db.setSubscriptionNotifications(serviceId, url, enabled)
    }

    override fun groups(serviceId: Int, url: String): Flow<List<GroupChoice>> =
        db.observeGroupChoices(serviceId, url)

    override suspend fun setInGroup(serviceId: Int, url: String, groupId: Long, isMember: Boolean) =
        withContext(Dispatchers.IO) {
            db.setChannelInGroup(serviceId, url, groupId, isMember)
        }

    override fun openPlaylist(activity: PlatformActivity, playlist: PlaylistItem) {
        navigator.push(DesktopRoute.RemotePlaylist(playlist.serviceId, playlist.url, playlist.name))
    }

    private fun toTabPage(items: List<InfoItem>, next: Page?): ChannelTabPage {
        val videos = items.filterIsInstance<StreamInfoItem>()
            .map { it.toVideoItem() }
            .withDatabaseProgress(db)
        val playlists = items.filterIsInstance<PlaylistInfoItem>().map { pl ->
            PlaylistItem(
                serviceId = pl.serviceId,
                url = pl.url,
                name = pl.name,
                thumbnailUrl = Images.best(pl.thumbnails) ?: Images.small(pl.thumbnails),
                videoCount = pl.streamCount
            )
        }
        return ChannelTabPage(videos = videos, playlists = playlists, next = next)
    }

    private fun ListLinkHandler.sortedAs(sort: ChannelSort): ListLinkHandler {
        val filter = when (sort) {
            ChannelSort.LATEST -> null
            ChannelSort.POPULAR -> "popular"
            ChannelSort.OLDEST -> "oldest"
        }
        return ListLinkHandler(url, url, id, contentFilters, filter)
    }
}
