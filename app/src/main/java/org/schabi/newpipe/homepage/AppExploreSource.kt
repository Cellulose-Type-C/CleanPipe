package org.schabi.newpipe.homepage

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.cleanpipe.home.ExploreChannel
import org.cleanpipe.home.ExploreChannelGroup
import org.cleanpipe.home.ExploreKiosk
import org.cleanpipe.home.ExploreKioskKind
import org.cleanpipe.home.ExploreSource
import org.cleanpipe.ui.VideoItem
import org.schabi.newpipe.extractor.ServiceList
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

    override val kiosks: List<ExploreKiosk> by lazy {
        val list = service.kioskList
        val default = list.defaultKioskId
        val videos = (listOf(default) + list.availableKiosks.filter { it != default })
            .map { ExploreKiosk(it, KioskTranslator.getTranslatedKioskName(it, app)) }
        videos + ExploreKiosk(CHANNELS_ID, KioskTranslator.getTranslatedKioskName(CHANNELS_ID, app), ExploreKioskKind.CHANNELS)
    }

    override suspend fun load(kioskId: String): List<VideoItem> {
        val url = service.kioskList.getListLinkHandlerFactoryByType(kioskId).fromId(kioskId).url
        val info = ExtractorHelper.getKioskInfo(service.serviceId, url, false).awaitOnIo()
        return info.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }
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
