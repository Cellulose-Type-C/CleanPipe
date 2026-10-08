package org.schabi.newpipe.homepage

import android.content.Context
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.cleanpipe.home.ExploreChannel
import org.cleanpipe.home.ExploreChannelGroup
import org.cleanpipe.home.ExploreKiosk
import org.cleanpipe.home.ExploreKioskKind
import org.cleanpipe.home.ExplorePage
import org.cleanpipe.home.ExploreSource
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.newui.toVideoItem
import org.schabi.newpipe.util.ExtractorHelper
import org.schabi.newpipe.util.KioskTranslator
import org.schabi.newpipe.util.awaitOnIo
import org.schabi.newpipe.util.image.ImageStrategy

/**
 * Explore's lists are the kiosks the YouTube extractor offers, and the channels it suggests to
 * browse, which are not a kiosk as they are not videos.
 */
class AppExploreSource(context: Context) : ExploreSource {
    private val app = context.applicationContext
    private val service = ServiceList.YouTube

    /** The page which follows the last one given of each list, for the lists which have more. */
    private val nextPages = ConcurrentHashMap<String, Page>()

    override val kiosks: List<ExploreKiosk> by lazy {
        val list = service.kioskList
        val default = list.defaultKioskId
        val videos = (listOf(default) + list.availableKiosks.filter { it != default })
            .map { ExploreKiosk(it, KioskTranslator.getTranslatedKioskName(it, app)) }
        videos + ExploreKiosk(CHANNELS_ID, KioskTranslator.getTranslatedKioskName(CHANNELS_ID, app), ExploreKioskKind.CHANNELS)
    }

    override suspend fun load(kioskId: String): ExplorePage {
        val info = ExtractorHelper.getKioskInfo(service.serviceId, kioskUrl(kioskId), false)
            .awaitOnIo()
        return page(kioskId, info.relatedItems, info.nextPage)
    }

    override suspend fun loadMore(kioskId: String): ExplorePage = withContext(Dispatchers.IO) {
        val next = nextPages[kioskId] ?: return@withContext ExplorePage(emptyList(), hasMore = false)
        val items = KioskInfo.getMoreItems(service, kioskUrl(kioskId), next)
        page(kioskId, items.items, items.nextPage)
    }

    private fun kioskUrl(kioskId: String): String = service.kioskList.getListLinkHandlerFactoryByType(kioskId).fromId(kioskId).url

    /** Keeps the page which follows, so that [loadMore] gets it, and gives the videos of this one. */
    private fun page(kioskId: String, items: List<InfoItem>, next: Page?): ExplorePage {
        if (next == null) {
            nextPages.remove(kioskId)
        } else {
            nextPages[kioskId] = next
        }
        return ExplorePage(
            videos = items.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() },
            hasMore = next != null
        )
    }

    override suspend fun loadChannels(kioskId: String): List<ExploreChannelGroup> = withContext(Dispatchers.IO) {
        val extractor = service.browseChannelsExtractor
        extractor.fetchPage()
        extractor.shelves.map { shelf ->
            ExploreChannelGroup(
                title = shelf.title(),
                channels = shelf.channels().map { channel ->
                    ExploreChannel(
                        serviceId = service.serviceId,
                        url = channel.url,
                        name = channel.name,
                        avatarUrl = ImageStrategy.imageListToDbUrl(channel.thumbnails),
                        subscriberCount = channel.subscriberCount,
                        isVerified = channel.isVerified
                    )
                }
            )
        }
    }

    private companion object {
        const val CHANNELS_ID = "channels"
    }
}
