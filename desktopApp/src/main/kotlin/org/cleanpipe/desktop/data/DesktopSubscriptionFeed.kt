package org.cleanpipe.desktop.data

import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.cleanpipe.subscriptions.Channel
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.feed.FeedState
import org.cleanpipe.ui.feed.FeedUpdate
import org.cleanpipe.ui.feed.SubscriptionFeed
import org.cleanpipe.ui.platform.PlatformLog
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.feed.FeedInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

internal class DesktopSubscriptionFeed(
    private val db: DesktopDatabase,
    private val settings: DesktopSettingsStore,
    private val metadata: DesktopMetadataCache
) : SubscriptionFeed {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val updateState = MutableStateFlow<FeedUpdate>(FeedUpdate.Idle)
    private var refreshJob: Job? = null

    override val state: Flow<FeedState> = combine(db.observeFeedItems(), updateState) { (videos, count, updatedAt), upd ->
        FeedState(
            videos = videos,
            channelCount = count,
            lastUpdated = updatedAt,
            update = upd
        )
    }.flowOn(Dispatchers.IO)

    override fun refresh(onlyIfStale: Boolean) {
        if (refreshJob?.isActive == true) return
        val channels = db.listSubscriptions()
        if (channels.isEmpty()) return

        refreshJob = scope.launch {
            if (onlyIfStale) {
                val intervalMs = settings.current.feedRefreshIntervalHours.coerceAtLeast(1) * 3_600_000L
                val oldestChecked = db.observeFeedItems().first().third
                if (oldestChecked != null && Instant.now().toEpochMilli() - oldestChecked.toEpochMilli() < intervalMs) {
                    return@launch
                }
            }
            val total = channels.size
            val done = AtomicInteger(0)
            updateState.value = FeedUpdate.Running(0, total)
            val semaphore = Semaphore(4)
            var lastFailure: Throwable? = null

            runCatching {
                channels.map { ch ->
                    async {
                        semaphore.withPermit {
                            runCatching { fetchChannelVideos(ch) }
                                .onSuccess { items -> db.replaceChannelFeedItems(ch.id, items) }
                                .onFailure { err ->
                                    PlatformLog.w(TAG, "Failed feed refresh for ${ch.name}", err)
                                    lastFailure = err
                                }
                            updateState.value = FeedUpdate.Running(done.incrementAndGet(), total)
                        }
                    }
                }.awaitAll()
            }

            val failure = lastFailure
            updateState.value = if (failure != null && done.get() == 0) {
                FeedUpdate.Failed(failure)
            } else {
                FeedUpdate.Idle
            }
        }
    }

    private fun fetchChannelVideos(channel: Channel): List<VideoItem> {
        val service = NewPipe.getService(channel.serviceId)
        val items: List<StreamInfoItem> = runCatching {
            FeedInfo.getInfo(service, channel.url).relatedItems.filterIsInstance<StreamInfoItem>()
        }.getOrElse {
            val info = ChannelInfo.getInfo(service, channel.url)
            val videoTab = info.tabs.firstOrNull { ChannelTabs.VIDEOS in it.contentFilters }
                ?: info.tabs.firstOrNull()
                ?: return emptyList()
            ChannelTabInfo.getInfo(service, videoTab).relatedItems.filterIsInstance<StreamInfoItem>()
        }
        return items.map { item ->
            item.toVideoItem().copy(
                channelName = item.uploaderName?.takeIf { it.isNotBlank() } ?: channel.name,
                channelUrl = item.uploaderUrl?.takeIf { it.isNotBlank() } ?: channel.url,
                channelAvatarUrl = item.uploaderAvatars.firstOrNull()?.url ?: channel.avatarUrl
            )
        }
    }

    private companion object {
        const val TAG = "DesktopSubFeed"
    }
}
