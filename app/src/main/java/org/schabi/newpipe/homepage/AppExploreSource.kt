package org.schabi.newpipe.homepage

import android.content.Context
import kotlinx.coroutines.rx3.await
import org.cleanpipe.home.ExploreKiosk
import org.cleanpipe.home.ExploreSource
import org.cleanpipe.ui.VideoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.newui.toVideoItem
import org.schabi.newpipe.util.ExtractorHelper
import org.schabi.newpipe.util.KioskTranslator

/** Explore's lists are the kiosks the YouTube extractor offers. */
class AppExploreSource(context: Context) : ExploreSource {
    private val app = context.applicationContext
    private val service = ServiceList.YouTube

    override val kiosks: List<ExploreKiosk> by lazy {
        val list = service.kioskList
        val default = list.defaultKioskId
        (listOf(default) + list.availableKiosks.filter { it != default })
            .map { ExploreKiosk(it, KioskTranslator.getTranslatedKioskName(it, app)) }
    }

    override suspend fun load(kioskId: String): List<VideoItem> {
        val url = service.kioskList.getListLinkHandlerFactoryByType(kioskId).fromId(kioskId).url
        val info = ExtractorHelper.getKioskInfo(service.serviceId, url, false).await()
        return info.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }
    }
}
